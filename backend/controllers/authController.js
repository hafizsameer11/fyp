const bcrypt = require('bcryptjs');
const jwt = require('jsonwebtoken');
const { pool } = require('../db/pool');

async function register(req, res) {
  try {
    const { email, password, name } = req.body;
    if (!email || !password) {
      return res.status(400).json({ error: 'email and password required' });
    }

    const lowerEmail = String(email).toLowerCase().trim();
    const existing = await pool.query('SELECT id FROM teachers WHERE email = $1', [lowerEmail]);
    if (existing.rowCount > 0) {
      return res.status(409).json({ error: 'Email already registered' });
    }

    const password_hash = await bcrypt.hash(password, 10);
    const created = await pool.query(
      `INSERT INTO teachers (email, password_hash, name)
       VALUES ($1, $2, $3)
       RETURNING id, email, name`,
      [lowerEmail, password_hash, name || ''],
    );
    const teacher = created.rows[0];
    const token = signToken(teacher);

    return res.status(201).json({ token, teacher });
  } catch (e) {
    return res.status(500).json({ error: e.message });
  }
}

async function login(req, res) {
  try {
    const { email, password } = req.body;
    if (!email || !password) {
      return res.status(400).json({ error: 'email and password required' });
    }

    const lowerEmail = String(email).toLowerCase().trim();
    const result = await pool.query(
      'SELECT id, email, name, password_hash FROM teachers WHERE email = $1',
      [lowerEmail],
    );
    if (result.rowCount === 0) {
      return res.status(401).json({ error: 'Invalid credentials' });
    }

    const teacher = result.rows[0];
    const ok = await bcrypt.compare(password, teacher.password_hash);
    if (!ok) {
      return res.status(401).json({ error: 'Invalid credentials' });
    }

    const token = signToken(teacher);
    return res.json({
      token,
      teacher: { id: teacher.id, email: teacher.email, name: teacher.name },
    });
  } catch (e) {
    return res.status(500).json({ error: e.message });
  }
}

function signToken(teacher) {
  return jwt.sign(
    { sub: String(teacher.id), email: teacher.email },
    process.env.JWT_SECRET,
    { expiresIn: process.env.JWT_EXPIRES_IN || '7d' },
  );
}

module.exports = { register, login };
