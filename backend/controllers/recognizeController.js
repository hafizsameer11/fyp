const { pool } = require('../db/pool');
const { runRecognition } = require('../services/recognitionPipeline');

async function recognize(req, res) {
  try {
    const file = req.file;
    if (!file) return res.status(400).json({ error: 'image file required' });

    const rosterRows = await pool.query(
      `SELECT s.roll_no, s.name, se.vector::text AS vector_text
       FROM students s
       JOIN student_embeddings se ON se.student_id = s.id
       WHERE s.teacher_id = $1`,
      [Number(req.teacherId)],
    );

    const rosterMap = new Map();
    const nameByRoll = new Map();
    for (const row of rosterRows.rows) {
      const parsed = row.vector_text.slice(1, -1).split(',').map(Number);
      if (!rosterMap.has(row.roll_no)) rosterMap.set(row.roll_no, []);
      rosterMap.get(row.roll_no).push({ vector: parsed });
      if (!nameByRoll.has(row.roll_no)) nameByRoll.set(row.roll_no, row.name || null);
    }

    const roster = Array.from(rosterMap.entries()).map(([roll_no, embeddings]) => ({ roll_no, embeddings }));
    const debug = req.query.debug === '1' || req.query.debug === 'true';
    const { matches, unknown, decisions } = await runRecognition(file.buffer, roster, {
      includeUnknown: debug,
      includeDebug: debug,
    });

    const enrichedMatches = matches.map((m) => ({ ...m, name: nameByRoll.get(m.roll_no) || null }));

    if (debug) {
      return res.json({
        matches: enrichedMatches,
        unknown,
        decisions,
        totals: {
          matches: enrichedMatches.length,
          unknown: unknown.length,
        },
      });
    }

    return res.json(enrichedMatches);
  } catch (e) {
    return res.status(500).json({ error: e.message });
  }
}

module.exports = { recognize };
