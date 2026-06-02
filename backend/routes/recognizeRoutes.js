const express = require('express');
const multer = require('multer');
const { authRequired } = require('../middleware/auth');
const { recognize } = require('../controllers/recognizeController');

const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: (Number(process.env.MAX_IMAGE_MB) || 8) * 1024 * 1024 },
});

const router = express.Router();
router.use(authRequired);
router.post('/', upload.single('image'), recognize);

module.exports = router;
