const express = require('express');
const multer = require('multer');
const { authRequired } = require('../middleware/auth');
const {
  createSession,
  listSessions,
  getSession,
  captureSession,
  startLiveSession,
  stopLiveSession,
} = require('../controllers/sessionController');

const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: (Number(process.env.MAX_IMAGE_MB) || 8) * 1024 * 1024 },
});

const router = express.Router();
router.use(authRequired);
router.post('/', createSession);
router.get('/', listSessions);
router.get('/:id', getSession);
router.post('/:id/live/start', startLiveSession);
router.post('/:id/live/stop', stopLiveSession);
router.post('/:id/capture', upload.single('image'), captureSession);

module.exports = router;
