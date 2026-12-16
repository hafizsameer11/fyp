/** Simple in-memory rate limiter (per IP + route). */

const buckets = new Map();

function rateLimit({ windowMs = 60_000, max = 30, keyPrefix = '' }) {
  return (req, res, next) => {
    const ip = req.ip || req.socket?.remoteAddress || 'unknown';
    const key = `${keyPrefix}:${ip}`;
    const now = Date.now();
    let entry = buckets.get(key);
    if (!entry || now - entry.start > windowMs) {
      entry = { start: now, count: 0 };
      buckets.set(key, entry);
    }
    entry.count += 1;
    if (entry.count > max) {
      return res.status(429).json({ error: 'too_many_requests' });
    }
    return next();
  };
}

module.exports = { rateLimit };
