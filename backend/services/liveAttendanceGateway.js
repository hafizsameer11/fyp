const { WebSocketServer } = require('ws');
const jwt = require('jsonwebtoken');
const { pool } = require('../db/pool');
const { runRecognition, runTrustedCropRecognition } = require('./recognitionPipeline');
const { LiveFrameProcessor } = require('./liveFrameProcessor');

function toJson(ws, payload) {
  try {
    ws.send(JSON.stringify(payload));
  } catch {
    // ignore closed sockets
  }
}

class LiveAttendanceGateway {
  constructor({ server }) {
    this.wss = new WebSocketServer({ server, path: '/ws/live-attendance' });
    this.clients = new Map();
    this.sessionRooms = new Map();
    this.liveState = new Map();
    /** @type {Map<number, { roster: Array, names: Map, fetchedAt: number }>} */
    this.rosterCache = new Map();
    this.processor = new LiveFrameProcessor({
      onProcess: async (job) => this.processFrame(job),
    });
  }

  invalidateRosterCache(teacherId) {
    if (Number.isFinite(teacherId)) this.rosterCache.delete(teacherId);
  }

  async loadRoster(teacherId) {
    const cached = this.rosterCache.get(teacherId);
    if (cached) return cached;
    const rosterRows = await pool.query(
      `SELECT s.roll_no, s.name, se.vector::text AS vector_text
       FROM students s
       JOIN student_embeddings se ON se.student_id = s.id
       WHERE s.teacher_id = $1`,
      [teacherId],
    );
    const rosterMap = new Map();
    const names = new Map();
    for (const row of rosterRows.rows) {
      const parsed = row.vector_text.slice(1, -1).split(',').map(Number);
      if (!rosterMap.has(row.roll_no)) rosterMap.set(row.roll_no, []);
      rosterMap.get(row.roll_no).push({ vector: parsed });
      if (!names.has(row.roll_no)) names.set(row.roll_no, row.name || null);
    }
    const roster = Array.from(rosterMap.entries()).map(([roll_no, embeddings]) => ({ roll_no, embeddings }));
    const entry = { roster, names, fetchedAt: Date.now() };
    this.rosterCache.set(teacherId, entry);
    return entry;
  }

  start() {
    this.wss.on('connection', (ws) => this.onConnection(ws));
  }

  onConnection(ws) {
    const client = {
      ws,
      teacherId: null,
      teacherEmail: null,
      sessionId: null,
    };
    this.clients.set(ws, client);
    toJson(ws, { type: 'connected', message: 'Send auth first' });

    ws.on('message', (raw) => {
      this.onMessage(client, raw).catch((err) => {
        console.error('[live-ws] onMessage', err);
        toJson(client.ws, { type: 'error', error: 'internal_error' });
      });
    });
    ws.on('close', () => this.onClose(client));
    ws.on('error', () => this.onClose(client));
  }

  onClose(client) {
    if (client.sessionId) {
      const room = this.sessionRooms.get(client.sessionId);
      if (room) room.delete(client.ws);
    }
    this.clients.delete(client.ws);
  }

  async onMessage(client, raw) {
    let msg;
    try {
      msg = JSON.parse(String(raw));
    } catch {
      return toJson(client.ws, { type: 'error', error: 'invalid_json' });
    }

    if (msg.type === 'auth') {
      await this.auth(client, msg);
      return;
    }
    if (!client.teacherId) return toJson(client.ws, { type: 'error', error: 'unauthorized' });

    if (msg.type === 'join_session') return this.joinSession(client, Number(msg.session_id));
    if (msg.type === 'leave_session') return this.leaveSession(client);
    if (msg.type === 'frame') return this.handleFrame(client, msg);
    if (msg.type === 'tracked_face') return this.handleTrackedFace(client, msg);
    if (msg.type === 'crop_embed') return this.handleCropEmbed(client, msg);
    if (msg.type === 'escalate_full') return this.handleEscalateFull(client, msg);
    if (msg.type === 'stop_live') return this.stopLive(client, Number(msg.session_id));
    return toJson(client.ws, { type: 'error', error: 'unknown_message_type' });
  }

  async auth(client, msg) {
    const token = msg?.token;
    if (!token) return toJson(client.ws, { type: 'error', error: 'token_required' });
    try {
      const payload = jwt.verify(token, process.env.JWT_SECRET);
      client.teacherId = Number(payload.sub);
      client.teacherEmail = payload.email;
      return toJson(client.ws, { type: 'auth_ok', teacher_id: client.teacherId });
    } catch {
      return toJson(client.ws, { type: 'error', error: 'invalid_token' });
    }
  }

  async joinSession(client, sessionId) {
    if (!Number.isFinite(sessionId)) return toJson(client.ws, { type: 'error', error: 'invalid_session_id' });
    const check = await pool.query(
      'SELECT id FROM attendance_sessions WHERE id = $1 AND teacher_id = $2',
      [sessionId, client.teacherId],
    );
    if (!check.rowCount) return toJson(client.ws, { type: 'error', error: 'session_not_found' });

    if (!this.sessionRooms.has(sessionId)) this.sessionRooms.set(sessionId, new Set());
    this.sessionRooms.get(sessionId).add(client.ws);
    client.sessionId = sessionId;
    toJson(client.ws, { type: 'joined_session', session_id: sessionId });
  }

  leaveSession(client) {
    if (client.sessionId && this.sessionRooms.has(client.sessionId)) {
      this.sessionRooms.get(client.sessionId).delete(client.ws);
    }
    client.sessionId = null;
    toJson(client.ws, { type: 'left_session' });
  }

  async stopLive(client, sessionId) {
    if (!Number.isFinite(sessionId)) return toJson(client.ws, { type: 'error', error: 'invalid_session_id' });
    await pool.query(
      'UPDATE attendance_sessions SET status = $3, live_ended_at = NOW(), updated_at = NOW() WHERE id = $1 AND teacher_id = $2',
      [sessionId, client.teacherId, 'completed'],
    );
    this.liveState.delete(sessionId);
    this.invalidateRosterCache(client.teacherId);
    this.broadcast(sessionId, { type: 'live_stopped', session_id: sessionId });
  }

  async handleFrame(client, msg) {
    const sessionId = Number(msg.session_id || client.sessionId);
    if (!Number.isFinite(sessionId)) return toJson(client.ws, { type: 'error', error: 'session_required' });
    const base64 = msg?.image_base64;
    if (!base64 || typeof base64 !== 'string') return toJson(client.ws, { type: 'error', error: 'image_base64_required' });

    const commaIdx = base64.indexOf(',');
    const clean = commaIdx >= 0 ? base64.slice(commaIdx + 1) : base64;
    let buffer;
    try {
      buffer = Buffer.from(clean, 'base64');
    } catch {
      return toJson(client.ws, { type: 'error', error: 'invalid_base64' });
    }

    await pool.query(
      'UPDATE attendance_sessions SET status = $3, live_started_at = COALESCE(live_started_at, NOW()), updated_at = NOW() WHERE id = $1 AND teacher_id = $2',
      [sessionId, client.teacherId, 'live'],
    );

    const status = this.processor.enqueue(sessionId, {
      sessionId,
      teacherId: client.teacherId,
      buffer,
      imageWidth: Number(msg.image_width || 0),
      imageHeight: Number(msg.image_height || 0),
      ts: Number(msg.ts || Date.now()),
    });
    if (!status.accepted) {
      return toJson(client.ws, { type: 'frame_skipped', reason: status.reason, session_id: sessionId });
    }
    return toJson(client.ws, { type: 'frame_accepted', session_id: sessionId });
  }

  async handleTrackedFace(client, msg) {
    const sessionId = Number(msg.session_id || client.sessionId);
    if (!Number.isFinite(sessionId)) return toJson(client.ws, { type: 'error', error: 'session_required' });
    const trackId = Number(msg.track_id);
    if (!Number.isFinite(trackId)) return toJson(client.ws, { type: 'error', error: 'track_id_required' });
    const base64 = msg?.image_base64;
    if (!base64 || typeof base64 !== 'string') return toJson(client.ws, { type: 'error', error: 'image_base64_required' });

    const commaIdx = base64.indexOf(',');
    const clean = commaIdx >= 0 ? base64.slice(commaIdx + 1) : base64;
    let buffer;
    try {
      buffer = Buffer.from(clean, 'base64');
    } catch {
      return toJson(client.ws, { type: 'error', error: 'invalid_base64' });
    }

    await pool.query(
      'UPDATE attendance_sessions SET status = $3, live_started_at = COALESCE(live_started_at, NOW()), updated_at = NOW() WHERE id = $1 AND teacher_id = $2',
      [sessionId, client.teacherId, 'live'],
    );

    const status = this.processor.enqueueTracked(sessionId, trackId, {
      sessionId,
      teacherId: client.teacherId,
      buffer,
      imageWidth: Number(msg.image_width || 0),
      imageHeight: Number(msg.image_height || 0),
      ts: Number(msg.ts || Date.now()),
      trackId,
      fullImageWidth: Number(msg.full_image_width || 0),
      fullImageHeight: Number(msg.full_image_height || 0),
      boxInFull: msg.box_in_full && typeof msg.box_in_full === 'object' ? msg.box_in_full : null,
    });
    if (!status.accepted) {
      return toJson(client.ws, { type: 'tracked_face_skipped', reason: status.reason, session_id: sessionId, track_id: trackId });
    }
    return toJson(client.ws, { type: 'tracked_face_accepted', session_id: sessionId, track_id: trackId });
  }

  async handleCropEmbed(client, msg) {
    const sessionId = Number(msg.session_id || client.sessionId);
    if (!Number.isFinite(sessionId)) return toJson(client.ws, { type: 'error', error: 'session_required' });
    const trackId = Number(msg.track_id);
    if (!Number.isFinite(trackId)) return toJson(client.ws, { type: 'error', error: 'track_id_required' });
    const base64 = msg?.image_base64;
    if (!base64 || typeof base64 !== 'string') return toJson(client.ws, { type: 'error', error: 'image_base64_required' });

    const commaIdx = base64.indexOf(',');
    const clean = commaIdx >= 0 ? base64.slice(commaIdx + 1) : base64;
    let buffer;
    try {
      buffer = Buffer.from(clean, 'base64');
    } catch {
      return toJson(client.ws, { type: 'error', error: 'invalid_base64' });
    }

    await pool.query(
      'UPDATE attendance_sessions SET status = $3, live_started_at = COALESCE(live_started_at, NOW()), updated_at = NOW() WHERE id = $1 AND teacher_id = $2',
      [sessionId, client.teacherId, 'live'],
    );

    const status = this.processor.enqueueCropEmbed(sessionId, trackId, {
      sessionId,
      teacherId: client.teacherId,
      buffer,
      imageWidth: Number(msg.image_width || 0),
      imageHeight: Number(msg.image_height || 0),
      ts: Number(msg.ts || Date.now()),
      trackId,
      fullImageWidth: Number(msg.full_image_width || 0),
      fullImageHeight: Number(msg.full_image_height || 0),
      boxInFull: msg.box_in_full && typeof msg.box_in_full === 'object' ? msg.box_in_full : null,
      trustedCrop: true,
      replyWs: client.ws,
    });
    if (!status.accepted) {
      return toJson(client.ws, { type: 'crop_embed_skipped', reason: status.reason, session_id: sessionId, track_id: trackId });
    }
    return toJson(client.ws, { type: 'crop_embed_accepted', session_id: sessionId, track_id: trackId });
  }

  async handleEscalateFull(client, msg) {
    const sessionId = Number(msg.session_id || client.sessionId);
    if (!Number.isFinite(sessionId)) return toJson(client.ws, { type: 'error', error: 'session_required' });
    const base64 = msg?.image_base64;
    if (!base64 || typeof base64 !== 'string') return toJson(client.ws, { type: 'error', error: 'image_base64_required' });

    const commaIdx = base64.indexOf(',');
    const clean = commaIdx >= 0 ? base64.slice(commaIdx + 1) : base64;
    let buffer;
    try {
      buffer = Buffer.from(clean, 'base64');
    } catch {
      return toJson(client.ws, { type: 'error', error: 'invalid_base64' });
    }

    const maxMb = Number(process.env.LIVE_ESCALATE_MAX_MB || 3);
    if (buffer.length > maxMb * 1024 * 1024) {
      return toJson(client.ws, { type: 'error', error: 'escalate_payload_too_large' });
    }

    await pool.query(
      'UPDATE attendance_sessions SET status = $3, live_started_at = COALESCE(live_started_at, NOW()), updated_at = NOW() WHERE id = $1 AND teacher_id = $2',
      [sessionId, client.teacherId, 'live'],
    );

    const status = this.processor.enqueueEscalate(sessionId, {
      sessionId,
      teacherId: client.teacherId,
      buffer,
      imageWidth: Number(msg.image_width || 0),
      imageHeight: Number(msg.image_height || 0),
      ts: Number(msg.ts || Date.now()),
      escalateFull: true,
      escalateReason: typeof msg.reason === 'string' ? msg.reason : null,
      relatedTrackIds: Array.isArray(msg.related_track_ids) ? msg.related_track_ids : null,
    });
    if (!status.accepted) {
      return toJson(client.ws, { type: 'escalate_skipped', reason: status.reason, session_id: sessionId });
    }
    return toJson(client.ws, { type: 'escalate_accepted', session_id: sessionId });
  }

  getLiveState(sessionId) {
    if (!this.liveState.has(sessionId)) {
      this.liveState.set(sessionId, {
        perRoll: new Map(),
      });
    }
    return this.liveState.get(sessionId);
  }

  requiredHitsForMatch(match, { trustedCrop = false } = {}) {
    const q = match?.quality;
    const minQuality = Number(process.env.MATCH_MIN_QUALITY_SCORE || 0.45);
    const lowScore = typeof q?.score === 'number' && q.score < minQuality;
    const rejectReasons = Array.isArray(q?.reject_reasons) ? q.reject_reasons : [];
    const meaningfulRejects = trustedCrop
      ? rejectReasons.filter((r) => r !== 'face_too_small')
      : rejectReasons;
    const lowQuality = lowScore || meaningfulRejects.length > 0;
    return lowQuality ? 5 : 2;
  }

  async processFrame(job) {
    const {
      sessionId,
      teacherId,
      buffer,
      imageWidth,
      imageHeight,
      trackId,
      fullImageWidth,
      fullImageHeight,
      boxInFull,
      trustedCrop,
      escalateFull,
      replyWs,
    } = job;
    const { roster, names } = await this.loadRoster(teacherId);

    const recOpts = { includeUnknown: true, includeDebug: false, liveMode: true };
    let matches = [];
    let unknown = [];
    try {
      const result = trustedCrop
        ? await runTrustedCropRecognition(buffer, roster, recOpts)
        : await runRecognition(buffer, roster, recOpts);
      matches = result.matches || [];
      unknown = result.unknown || [];
    } catch (err) {
      console.error('[live] processFrame recognition failed', err);
      if (Number.isFinite(trackId)) {
        this.broadcast(sessionId, {
          type: 'live_result',
          session_id: sessionId,
          faces: [],
          track_updates: [{
            track_id: trackId,
            roll_no: null,
            name: null,
            confidence: 0,
            status: 'unknown',
            reason: 'recognition_error',
          }],
          pipeline: trustedCrop ? 'crop_embed' : 'standard',
          totals: { present: 0, unknown: 1 },
        }, job.replyWs);
      }
      return;
    }

    const live = this.getLiveState(sessionId);
    const now = Date.now();
    const trackUpdates = [];

    if (Number.isFinite(trackId) && matches.length === 0 && (unknown || []).length === 0) {
      unknown = [{ confidence: 0, reason: roster.length === 0 ? 'no_enrolled_students' : 'no_face_in_crop', face_box: boxInFull || {} }];
    }

    const boxForMatch = (m) => {
      if (Number.isFinite(trackId) && boxInFull && (boxInFull.x != null || boxInFull.w != null)) {
        return {
          x: Number(boxInFull.x || 0),
          y: Number(boxInFull.y || 0),
          w: Number(boxInFull.w || 0),
          h: Number(boxInFull.h || 0),
        };
      }
      return m.face_box || {};
    };

    for (const m of matches) {
      const key = m.roll_no;
      const prev = live.perRoll.get(key) || { hits: 0, confirmed: false, bestConfidence: 0 };
      const required = this.requiredHitsForMatch(m, { trustedCrop });
      const hits = prev.hits + 1;
      const confirmedNow = prev.confirmed || hits >= required;
      const fb = boxForMatch(m);
      const item = {
        hits,
        required,
        confirmed: confirmedNow,
        bestConfidence: Math.max(prev.bestConfidence || 0, Number(m.confidence || 0)),
        lastSeenAt: now,
        face_box: fb,
        name: names.get(key) || null,
        lastTrackId: Number.isFinite(trackId) ? trackId : prev.lastTrackId,
      };
      live.perRoll.set(key, item);
      if (Number.isFinite(trackId)) {
        trackUpdates.push({
          track_id: trackId,
          roll_no: key,
          name: item.name,
          confidence: Number(m.confidence || 0),
          status: 'present',
        });
      }
    }

    for (const u of unknown || []) {
      if (!Number.isFinite(trackId)) continue;
      trackUpdates.push({
        track_id: trackId,
        roll_no: null,
        name: null,
        confidence: Number(u.confidence || 0),
        status: 'unknown',
        reason: u.reason || 'unknown',
      });
    }

    const allConfirmed = [];
    for (const [rollKey, item] of live.perRoll.entries()) {
      if (!item.confirmed) continue;
      allConfirmed.push({
        roll_no: rollKey,
        name: item.name,
        confidence: item.bestConfidence,
        box: item.face_box || {},
        status: 'present',
        track_id: item.lastTrackId ?? null,
      });
    }

    for (const p of allConfirmed) {
      await pool.query(
        `INSERT INTO attendance_records (session_id, roll_no, confidence, face_box)
         VALUES ($1, $2, $3, $4::jsonb)
         ON CONFLICT (session_id, roll_no)
         DO UPDATE SET
           confidence = GREATEST(attendance_records.confidence, EXCLUDED.confidence),
           face_box = EXCLUDED.face_box`,
        [sessionId, p.roll_no, p.confidence, JSON.stringify(p.box || {})],
      );
    }

    if (process.env.LIVE_DEBUG_LOG === '1' || trackUpdates.length > 0) {
      const topMatch = matches[0];
      console.info('[live] processFrame', {
        sessionId,
        trackId: trackId ?? null,
        pipeline: trustedCrop ? 'crop_embed' : escalateFull ? 'escalate_full' : 'standard',
        rosterSize: roster.length,
        matchRoll: topMatch?.roll_no ?? null,
        matchConf: topMatch?.confidence ?? null,
        confirmed: allConfirmed.length,
        trackUpdates: trackUpdates.length,
      });
    }

    const unknownFaces = Number.isFinite(trackId)
      ? (unknown || []).map((u) => ({
          box: boxInFull && (boxInFull.x != null || boxInFull.w != null)
            ? { x: Number(boxInFull.x || 0), y: Number(boxInFull.y || 0), w: Number(boxInFull.w || 0), h: Number(boxInFull.h || 0) }
            : (u.face_box || {}),
          roll_no: null,
          name: null,
          confidence: u.confidence || 0,
          status: 'unknown',
          reason: u.reason || 'unknown',
          track_id: trackId,
        }))
      : (unknown || []).map((u) => ({
          box: u.face_box || {},
          roll_no: null,
          name: null,
          confidence: u.confidence || 0,
          status: 'unknown',
          reason: u.reason || 'unknown',
        }));

    const facesPayload = [
      ...allConfirmed.map((c) => ({
        box: c.box || {},
        roll_no: c.roll_no,
        name: c.name,
        confidence: c.confidence,
        status: 'present',
        track_id: c.track_id ?? undefined,
      })),
      ...unknownFaces,
    ];

    const fullW = Number.isFinite(trackId) && fullImageWidth ? fullImageWidth : imageWidth;
    const fullH = Number.isFinite(trackId) && fullImageHeight ? fullImageHeight : imageHeight;

    this.broadcast(sessionId, {
      type: 'live_result',
      session_id: sessionId,
      faces: facesPayload,
      track_updates: trackUpdates,
      image_width: fullW || null,
      image_height: fullH || null,
      pipeline: trustedCrop ? 'crop_embed' : escalateFull ? 'escalate_full' : 'standard',
      totals: {
        present: allConfirmed.length,
        unknown: Number.isFinite(trackId) ? (unknown || []).length : (unknown || []).length,
      },
    }, replyWs);
  }

  /** @param {import('ws').WebSocket} [replyWs] Direct reply if client missed session room join */
  broadcast(sessionId, payload, replyWs) {
    const room = this.sessionRooms.get(sessionId);
    let delivered = 0;
    if (room && room.size > 0) {
      for (const ws of room) {
        toJson(ws, payload);
        delivered += 1;
      }
    }
    if (replyWs && (!room || !room.has(replyWs))) {
      toJson(replyWs, payload);
      delivered += 1;
    }
    if (delivered === 0) {
      console.warn('[live] live_result not delivered — no room and no reply socket', sessionId);
    }
  }
}

let gatewayInstance = null;

function setupLiveAttendanceGateway({ server }) {
  gatewayInstance = new LiveAttendanceGateway({ server });
  gatewayInstance.start();
  return gatewayInstance;
}

function invalidateRosterCache(teacherId) {
  if (gatewayInstance) gatewayInstance.invalidateRosterCache(teacherId);
}

module.exports = { setupLiveAttendanceGateway, invalidateRosterCache };
