const { pool } = require('./pool');

async function initDb() {
  const sql = `
    CREATE EXTENSION IF NOT EXISTS vector;

    CREATE TABLE IF NOT EXISTS teachers (
      id BIGSERIAL PRIMARY KEY,
      email TEXT UNIQUE NOT NULL,
      password_hash TEXT NOT NULL,
      name TEXT NOT NULL DEFAULT '',
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );

    CREATE TABLE IF NOT EXISTS students (
      id BIGSERIAL PRIMARY KEY,
      teacher_id BIGINT NOT NULL REFERENCES teachers(id) ON DELETE CASCADE,
      name TEXT NOT NULL,
      roll_no TEXT NOT NULL,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      UNIQUE (teacher_id, roll_no)
    );

    CREATE INDEX IF NOT EXISTS idx_students_teacher_id ON students(teacher_id);

    CREATE TABLE IF NOT EXISTS student_images (
      id BIGSERIAL PRIMARY KEY,
      student_id BIGINT NOT NULL REFERENCES students(id) ON DELETE CASCADE,
      storage_key TEXT NOT NULL,
      mime TEXT NOT NULL DEFAULT 'image/jpeg',
      uploaded_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );

    CREATE TABLE IF NOT EXISTS student_embeddings (
      id BIGSERIAL PRIMARY KEY,
      student_id BIGINT NOT NULL REFERENCES students(id) ON DELETE CASCADE,
      vector VECTOR(512) NOT NULL,
      dim INT NOT NULL,
      model TEXT NOT NULL DEFAULT 'Facenet512',
      source_storage_key TEXT NOT NULL DEFAULT '',
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );

    CREATE INDEX IF NOT EXISTS idx_embeddings_student_id ON student_embeddings(student_id);

    CREATE TABLE IF NOT EXISTS attendance_sessions (
      id BIGSERIAL PRIMARY KEY,
      teacher_id BIGINT NOT NULL REFERENCES teachers(id) ON DELETE CASCADE,
      session_date DATE,
      status TEXT NOT NULL DEFAULT 'draft',
      captured_image_key TEXT NOT NULL DEFAULT '',
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
      updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );

    ALTER TABLE attendance_sessions
      ADD COLUMN IF NOT EXISTS session_date DATE;
    ALTER TABLE attendance_sessions
      ADD COLUMN IF NOT EXISTS live_started_at TIMESTAMPTZ;
    ALTER TABLE attendance_sessions
      ADD COLUMN IF NOT EXISTS live_ended_at TIMESTAMPTZ;

    CREATE INDEX IF NOT EXISTS idx_sessions_teacher_id ON attendance_sessions(teacher_id);

    CREATE TABLE IF NOT EXISTS attendance_records (
      id BIGSERIAL PRIMARY KEY,
      session_id BIGINT NOT NULL REFERENCES attendance_sessions(id) ON DELETE CASCADE,
      roll_no TEXT NOT NULL,
      confidence DOUBLE PRECISION NOT NULL,
      face_box JSONB,
      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
    );

    CREATE UNIQUE INDEX IF NOT EXISTS idx_attendance_session_roll
      ON attendance_records(session_id, roll_no);
  `;

  await pool.query(sql);
}

module.exports = { initDb };
