require('dotenv').config();
const bcrypt = require('bcryptjs');
const { pool } = require('../db/pool');
const { initDb } = require('../db/init');

async function main() {
  await initDb();

  const email = (process.env.SEED_TEACHER_EMAIL || 'teacher@example.com').toLowerCase().trim();
  const password = process.env.SEED_TEACHER_PASSWORD || 'teacher123';
  const name = process.env.SEED_TEACHER_NAME || 'Demo Teacher';

  const passwordHash = await bcrypt.hash(password, 10);

  const result = await pool.query(
    `INSERT INTO teachers (email, password_hash, name)
     VALUES ($1, $2, $3)
     ON CONFLICT (email)
     DO UPDATE SET password_hash = EXCLUDED.password_hash, name = EXCLUDED.name, updated_at = NOW()
     RETURNING id, email, name`,
    [email, passwordHash, name],
  );

  const teacher = result.rows[0];
  console.log('Teacher ready');
  console.log(`Email: ${teacher.email}`);
  console.log(`Password: ${password}`);
  console.log(`ID: ${teacher.id}`);

  await pool.end();
}

main().catch(async (err) => {
  console.error(err);
  try {
    await pool.end();
  } catch {
    // ignore close errors
  }
  process.exit(1);
});
