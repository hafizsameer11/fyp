const path = require('path');

const UPLOAD_ROOT = path.join(__dirname, '..', 'uploads');

function studentDir(studentId) {
  return path.join(UPLOAD_ROOT, 'students', String(studentId));
}

function sessionDir(sessionId) {
  return path.join(UPLOAD_ROOT, 'sessions', String(sessionId));
}

module.exports = { UPLOAD_ROOT, studentDir, sessionDir };
