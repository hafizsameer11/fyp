const crypto = require('crypto');

class LiveFrameProcessor {
  constructor({ onProcess }) {
    this.onProcess = onProcess;
    this.sessions = new Map();
    this.trackWindows = new Map();
    this.maxFps = Number(process.env.LIVE_MAX_FPS || 2);
    this.maxQueue = Number(process.env.LIVE_QUEUE_MAX || 4);
    this.minDiff = Number(process.env.LIVE_FRAME_DIFF_MIN || 6);
    this.trackedMinGapMs = Number(process.env.LIVE_TRACKED_MIN_GAP_MS || 2200);
    this.trackedMaxQueue = Number(process.env.LIVE_TRACKED_QUEUE_MAX || 8);
    this.cropEmbedMinGapMs = Number(process.env.LIVE_CROP_EMBED_MIN_GAP_MS || 1800);
    this.escalateMinGapMs = Number(process.env.LIVE_ESCALATE_MIN_GAP_MS || 8000);
    this.escalateWindows = new Map();
  }

  getState(sessionId) {
    if (!this.sessions.has(sessionId)) {
      this.sessions.set(sessionId, {
        queue: [],
        processing: false,
        lastAcceptedAt: 0,
        lastHash: null,
      });
    }
    return this.sessions.get(sessionId);
  }

  getTrackKey(sessionId, trackId) {
    return `${sessionId}:${trackId}`;
  }

  shouldSkipByRate(state, now) {
    const minGapMs = Math.floor(1000 / Math.max(1, this.maxFps));
    return now - state.lastAcceptedAt < minGapMs;
  }

  frameHash(buffer) {
    return crypto.createHash('md5').update(buffer.subarray(0, 8192)).digest();
  }

  hashDistance(a, b) {
    if (!a || !b || a.length !== b.length) return 999;
    let d = 0;
    for (let i = 0; i < a.length; i += 1) d += Math.abs(a[i] - b[i]);
    return d / a.length;
  }

  enqueue(sessionId, payload) {
    const state = this.getState(sessionId);
    const now = Date.now();
    if (this.shouldSkipByRate(state, now)) return { accepted: false, reason: 'rate_limited' };

    const currentHash = this.frameHash(payload.buffer);
    if (state.lastHash && this.hashDistance(currentHash, state.lastHash) < this.minDiff) {
      return { accepted: false, reason: 'frame_unchanged' };
    }

    state.lastHash = currentHash;
    state.lastAcceptedAt = now;
    if (state.queue.length >= this.maxQueue) state.queue.shift();
    state.queue.push(payload);
    this.process(sessionId).catch(() => {});
    return { accepted: true };
  }

  /**
   * Per-track face crops: separate rate limit (no full-frame hash diff).
   */
  enqueueTracked(sessionId, trackId, payload) {
    const state = this.getState(sessionId);
    const key = this.getTrackKey(sessionId, trackId);
    const now = Date.now();
    const last = this.trackWindows.get(key) || 0;
    if (now - last < this.trackedMinGapMs) return { accepted: false, reason: 'track_rate_limited' };
    this.trackWindows.set(key, now);

    if (state.queue.length >= this.trackedMaxQueue) state.queue.shift();
    state.queue.push({ ...payload, kind: 'crop', trackId });
    this.process(sessionId).catch(() => {});
    return { accepted: true };
  }

  /** Fast trusted-crop path (Android native); slightly higher cadence than legacy tracked_face. */
  enqueueCropEmbed(sessionId, trackId, payload) {
    const state = this.getState(sessionId);
    const key = this.getTrackKey(sessionId, trackId);
    const now = Date.now();
    const last = this.trackWindows.get(`${key}:embed`) || 0;
    if (now - last < this.cropEmbedMinGapMs) {
      console.debug('[live] crop_embed_rate_limited', { sessionId, trackId, gapMs: this.cropEmbedMinGapMs });
      return { accepted: false, reason: 'crop_embed_rate_limited' };
    }
    this.trackWindows.set(`${key}:embed`, now);

    if (state.queue.length >= this.trackedMaxQueue) {
      console.warn('[live] crop_embed queue overflow', { sessionId, trackId, depth: state.queue.length });
      state.queue.shift();
    }
    state.queue.push({ ...payload, kind: 'crop_embed', trackId, trustedCrop: true });
    this.process(sessionId).catch((err) => {
      console.error('[live] process queue error', { sessionId, err: err?.message });
    });
    return { accepted: true };
  }

  /** Full-frame escalation (YOLO / multi-face path); strict global per-session gap. */
  enqueueEscalate(sessionId, payload) {
    const state = this.getState(sessionId);
    const now = Date.now();
    const last = this.escalateWindows.get(sessionId) || 0;
    if (now - last < this.escalateMinGapMs) return { accepted: false, reason: 'escalate_rate_limited' };
    this.escalateWindows.set(sessionId, now);

    if (state.queue.length >= this.trackedMaxQueue) state.queue.shift();
    state.queue.push({ ...payload, kind: 'escalate', escalateFull: true });
    this.process(sessionId).catch(() => {});
    return { accepted: true };
  }

  async process(sessionId) {
    const state = this.getState(sessionId);
    if (state.processing) return;
    state.processing = true;
    try {
      while (state.queue.length) {
        const payload = state.queue.shift();
        await this.onProcess(payload);
      }
    } finally {
      state.processing = false;
    }
  }
}

module.exports = { LiveFrameProcessor };
