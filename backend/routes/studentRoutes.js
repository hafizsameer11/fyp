const express = require('express');
const multer = require('multer');
const { authRequired } = require('../middleware/auth');
const { createStudent, listStudents, getStudent, updateStudent } = require('../controllers/studentController');

const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: (Number(process.env.MAX_IMAGE_MB) || 8) * 1024 * 1024 },
});

const router = express.Router();
router.use(authRequired);
router.post('/', upload.array('images', 5), createStudent);
router.get('/', listStudents);
router.get('/:id', getStudent);
router.patch('/:id', updateStudent);

module.exports = router;
