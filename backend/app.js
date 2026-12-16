require('dotenv').config();
const express = require('express');
const cors = require('cors');
const path = require('path');
const fs = require('fs/promises');
const http = require('http');

const authRoutes = require('./routes/authRoutes');
const studentRoutes = require('./routes/studentRoutes');
const sessionRoutes = require('./routes/sessionRoutes');
const recognizeRoutes = require('./routes/recognizeRoutes');
const { UPLOAD_ROOT } = require('./utils/paths');
const { initDb } = require('./db/init');
const { pool } = require('./db/pool');
const { setupLiveAttendanceGateway } = require('./services/liveAttendanceGateway');
const { rateLimit } = require('./middleware/rateLimit');
const axios = require('axios');

const app = express();
const server = http.createServer(app);
const PORT = process.env.PORT || 4000;

const corsOriginEnv = process.env.CORS_ORIGIN;
const corsOrigin = !corsOriginEnv
  ? true
  : corsOriginEnv.includes(',')
    ? corsOriginEnv.split(',').map((s) => s.trim()).filter(Boolean)
    : corsOriginEnv;
app.use(cors({ origin: corsOrigin, credentials: true }));
app.use(express.json({ limit: '2mb' }));

app.get('/health', async (req, res) => {
  const out = { ok: true, db: 'down', face_service: 'unknown' };
  try {
    await pool.query('SELECT 1');
    out.db = 'up';
  } catch {
    out.ok = false;
  }
  const faceUrl = (process.env.PYTHON_SERVICE_URL || '').replace(/\/$/, '');
  if (faceUrl) {
    try {
      const headers = {};
      const token = process.env.PYTHON_SERVICE_TOKEN;
      if (token) headers['X-Internal-Token'] = token;
      const { data } = await axios.get(`${faceUrl}/health`, { headers, timeout: 5000 });
      out.face_service = data?.ok ? 'up' : 'degraded';
      if (!data?.ok) out.ok = false;
    } catch {
      out.face_service = 'down';
      out.ok = false;
    }
  }
  res.status(out.ok ? 200 : 503).json(out);
});

const authLimiter = rateLimit({ windowMs: 60_000, max: 20, keyPrefix: 'auth' });
const uploadLimiter = rateLimit({ windowMs: 60_000, max: 60, keyPrefix: 'upload' });

app.use('/auth/login', authLimiter);
app.use('/auth/register', authLimiter);
app.use('/students', uploadLimiter);
app.use('/sessions', uploadLimiter);
app.use('/recognize', uploadLimiter);

app.use('/auth', authRoutes);
app.use('/students', studentRoutes);
app.use('/sessions', sessionRoutes);
app.use('/recognize', recognizeRoutes);
app.use('/files', express.static(path.join(__dirname, 'uploads')));

async function start() {
  if (!process.env.JWT_SECRET) throw new Error('JWT_SECRET is required');
  await initDb();
  await fs.mkdir(UPLOAD_ROOT, { recursive: true });
  setupLiveAttendanceGateway({ server });
  server.listen(PORT, () => {
    console.log(`API listening on http://localhost:${PORT}`);
  });
}

start().catch((err) => {
  console.error(err);
  process.exit(1);
});
