const path = require('path');
const fs = require('fs/promises');
const { pool } = require('../db/pool');
const { sessionDir } = require('../utils/paths');
const { runRecognition } = require('../services/recognitionPipeline');

async function createSession(req, res) {
  try {
    const rawDate = typeof req.body?.session_date === 'string' ? req.body.session_date.trim() : '';
    const sessionDate = /^\d{4}-\d{2}-\d{2}$/.test(rawDate) ? rawDate : null;
    const created = await pool.query(
      `INSERT INTO attendance_sessions (teacher_id, session_date, status)
       VALUES ($1, $2, 'draft')
       RETURNING id, teacher_id, session_date, status, captured_image_key, live_started_at, live_ended_at, created_at, updated_at`,
      [Number(req.teacherId), sessionDate],
    );
    const s = created.rows[0];
    return res.status(201).json({
      _id: String(s.id),
      id: s.id,
      teacher_id: s.teacher_id,
      session_date: s.session_date,
      status: s.status,
      captured_image_key: s.captured_image_key,
      live_started_at: s.live_started_at,
      live_ended_at: s.live_ended_at,
      detected_students: [],
      createdAt: s.created_at,
      updatedAt: s.updated_at,
    });
  } catch (e) {
    return res.status(500).json({ error: e.message });
  }
}

async function listSessions(req, res) {
  try {
    const rows = await pool.query(
      `SELECT
         s.id,
         s.teacher_id,
         s.session_date,
         s.status,
         s.captured_image_key,
         s.live_started_at,
         s.live_ended_at,
         s.created_at,
         s.updated_at,
         COUNT(r.id)::int AS detected_count
       FROM attendance_sessions s
       LEFT JOIN attendance_records r ON r.session_id = s.id
       WHERE s.teacher_id = $1
       GROUP BY s.id
       ORDER BY s.created_at DESC
       LIMIT 100`,
      [Number(req.teacherId)],
    );

    const items = rows.rows.map((s) => ({
      _id: String(s.id),
      id: s.id,
      teacher_id: s.teacher_id,
      session_date: s.session_date,
      status: s.status,
      captured_image_key: s.captured_image_key,
      live_started_at: s.live_started_at,
      live_ended_at: s.live_ended_at,
      detected_count: s.detected_count,
      createdAt: s.created_at,
      updatedAt: s.updated_at,
    }));

    return res.json({ items });
  } catch (e) {
    return res.status(500).json({ error: e.message });
  }
}

async function buildSessionPayload(sessionId, teacherId) {
  const base = await pool.query(
    `SELECT id, teacher_id, session_date, status, captured_image_key, live_started_at, live_ended_at, created_at, updated_at
     FROM attendance_sessions
     WHERE id = $1 AND teacher_id = $2`,
    [sessionId, Number(teacherId)],
  );
  if (base.rowCount === 0) return null;

  const records = await pool.query(
    `SELECT r.roll_no, s.name, r.confidence, r.face_box, r.created_at
     FROM attendance_records r
     LEFT JOIN students s ON s.roll_no = r.roll_no AND s.teacher_id = $2
     WHERE r.session_id = $1
     ORDER BY r.id ASC`,
    [sessionId, Number(teacherId)],
  );

  const summary = await pool.query(
    `SELECT s.roll_no, s.name
     FROM students s
     WHERE s.teacher_id = $1
     ORDER BY s.roll_no ASC`,
    [Number(teacherId)],
  );

  const matchedSet = new Set(records.rows.map((r) => String(r.roll_no)));
  const absent = summary.rows.filter((s) => !matchedSet.has(String(s.roll_no)));
  const s = base.rows[0];

  return {
    _id: String(s.id),
    id: s.id,
    teacher_id: s.teacher_id,
    session_date: s.session_date,
    status: s.status,
    captured_image_key: s.captured_image_key,
    live_started_at: s.live_started_at,
    live_ended_at: s.live_ended_at,
    detected_students: records.rows.map((r) => ({
      roll_no: r.roll_no,
      name: r.name || null,
      confidence: r.confidence,
      face_box: r.face_box,
      created_at: r.created_at,
    })),
    absent_students: absent.map((a) => ({
      roll_no: a.roll_no,
      name: a.name,
    })),
    createdAt: s.created_at,
    updatedAt: s.updated_at,
  };
}

async function getSession(req, res) {
  try {
    const sessionId = Number(req.params.id);
    if (!Number.isFinite(sessionId)) return res.status(400).json({ error: 'Invalid session id' });

    const payload = await buildSessionPayload(sessionId, req.teacherId);
    if (!payload) return res.status(404).json({ error: 'Not found' });
    return res.json(payload);
  } catch (e) {
    return res.status(500).json({ error: e.message });
  }
}

async function captureSession(req, res) {
  const client = await pool.connect();
  let inTransaction = false;
  try {
    const sessionId = Number(req.params.id);
    if (!Number.isFinite(sessionId)) return res.status(400).json({ error: 'Invalid session id' });

    const sessionRes = await client.query(
      `SELECT id FROM attendance_sessions WHERE id = $1 AND teacher_id = $2`,
      [sessionId, Number(req.teacherId)],
    );
    if (sessionRes.rowCount === 0) return res.status(404).json({ error: 'Not found' });

    const file = req.file;
    if (!file) return res.status(400).json({ error: 'image file required' });

    const dir = sessionDir(sessionId);
    await fs.mkdir(dir, { recursive: true });
    const fname = `capture_${Date.now()}.jpg`;
    const storage_key = `sessions/${sessionId}/${fname}`;
    await fs.writeFile(path.join(dir, fname), file.buffer);

    const rosterRows = await client.query(
      `SELECT s.roll_no, se.vector::text AS vector_text
       FROM students s
       JOIN student_embeddings se ON se.student_id = s.id
       WHERE s.teacher_id = $1`,
      [Number(req.teacherId)],
    );

    const rosterMap = new Map();
    for (const row of rosterRows.rows) {
      const parsed = row.vector_text.slice(1, -1).split(',').map(Number);
      if (!rosterMap.has(row.roll_no)) rosterMap.set(row.roll_no, []);
      rosterMap.get(row.roll_no).push({ vector: parsed });
    }
    const roster = Array.from(rosterMap.entries()).map(([roll_no, embeddings]) => ({ roll_no, embeddings }));

    const recognition = await runRecognition(file.buffer, roster, {
      classPhoto: true,
      includeUnknown: true,
    });
    const { matches, faces, unknown, raw_faces_count: rawFacesCount } = recognition;

    await client.query('BEGIN');
    inTransaction = true;
    await client.query(
      `UPDATE attendance_sessions
       SET captured_image_key = $2, updated_at = NOW()
       WHERE id = $1`,
      [sessionId, storage_key],
    );
    await client.query('DELETE FROM attendance_records WHERE session_id = $1', [sessionId]);

    for (const m of matches) {
      await client.query(
        `INSERT INTO attendance_records (session_id, roll_no, confidence, face_box)
         VALUES ($1, $2, $3, $4::jsonb)`,
        [sessionId, m.roll_no, m.confidence, JSON.stringify(m.face_box || {})],
      );
    }
    await client.query('COMMIT');
    inTransaction = false;

    const payload = await buildSessionPayload(sessionId, req.teacherId);
    if (!payload) return res.status(404).json({ error: 'Not found' });
    const body = {
      ...payload,
      capture_stats: {
        faces_detected: (faces || []).length,
        raw_faces_detected: rawFacesCount ?? (faces || []).length,
        faces_matched: matches.length,
        faces_unmatched: (unknown || []).length,
        unmatched_reasons: (unknown || []).map((u) => u.reason || 'unknown'),
      },
    };
    if (req.query.debug === '1') {
      body.debug = {
        matches: matches.map((m) => ({
          roll_no: m.roll_no,
          confidence: m.confidence,
          face_box: m.face_box,
        })),
        unknown: (unknown || []).map((u) => ({
          confidence: u.confidence,
          reason: u.reason,
          face_box: u.face_box,
        })),
      };
    }
    return res.json(body);
  } catch (e) {
    if (inTransaction) await client.query('ROLLBACK');
    return res.status(500).json({ error: e.message });
  } finally {
    client.release();
  }
}

async function startLiveSession(req, res) {
  try {
    const sessionId = Number(req.params.id);
    if (!Number.isFinite(sessionId)) return res.status(400).json({ error: 'Invalid session id' });
    const updated = await pool.query(
      `UPDATE attendance_sessions
       SET status = 'live', live_started_at = COALESCE(live_started_at, NOW()), live_ended_at = NULL, updated_at = NOW()
       WHERE id = $1 AND teacher_id = $2
       RETURNING id`,
      [sessionId, Number(req.teacherId)],
    );
    if (!updated.rowCount) return res.status(404).json({ error: 'Not found' });
    return getSession({ ...req, params: { id: String(sessionId) } }, res);
  } catch (e) {
    return res.status(500).json({ error: e.message });
  }
}

async function stopLiveSession(req, res) {
  try {
    const sessionId = Number(req.params.id);
    if (!Number.isFinite(sessionId)) return res.status(400).json({ error: 'Invalid session id' });
    const updated = await pool.query(
      `UPDATE attendance_sessions
       SET status = 'completed', live_ended_at = NOW(), updated_at = NOW()
       WHERE id = $1 AND teacher_id = $2
       RETURNING id`,
      [sessionId, Number(req.teacherId)],
    );
    if (!updated.rowCount) return res.status(404).json({ error: 'Not found' });
    return getSession({ ...req, params: { id: String(sessionId) } }, res);
  } catch (e) {
    return res.status(500).json({ error: e.message });
  }
}

module.exports = {
  createSession,
  listSessions,
  getSession,
  captureSession,
  startLiveSession,
  stopLiveSession,
};
