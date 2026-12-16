const path = require('path');
const fs = require('fs/promises');
const sharp = require('sharp');
const { pool } = require('../db/pool');
const { studentDir } = require('../utils/paths');
const { resizeToJpeg } = require('../utils/imageResize');
const { extractFacesAndEmbeddings, extractTrustedCropEmbeddings } = require('../services/pythonClient');
const { invalidateRosterCache } = require('../services/liveAttendanceGateway');

function boxArea(box) {
  if (!box || typeof box.w !== 'number' || typeof box.h !== 'number') return 0;
  return box.w * box.h;
}

function pickBestFace(faces) {
  if (!faces.length) return null;
  let best = faces[0];
  let bestArea = boxArea(faces[0].face_box);
  for (let i = 1; i < faces.length; i += 1) {
    const a = boxArea(faces[i].face_box);
    if (a > bestArea) {
      bestArea = a;
      best = faces[i];
    }
  }
  return best;
}

function isOnlyFaceTooSmall(quality = {}) {
  const reasons = Array.isArray(quality.reject_reasons) ? quality.reject_reasons : [];
  return reasons.length > 0 && reasons.every((r) => r === 'face_too_small');
}

function shouldAcceptBlurWarning(quality = {}) {
  const reasons = Array.isArray(quality.reject_reasons) ? quality.reject_reasons : [];
  if (!reasons.length || !reasons.every((r) => r === 'image_too_blurry')) return false;
  const blur = Number(quality.blur || 0);
  const hardReject = Number(process.env.ENROLL_BLUR_HARD_REJECT ?? 10);
  return blur >= hardReject;
}

async function cropAroundFaceJpeg(buffer, faceBox, padFraction = 0.22) {
  const image = sharp(buffer);
  const meta = await image.metadata();
  const width = Number(meta.width || 0);
  const height = Number(meta.height || 0);
  if (!width || !height) return null;

  const x = Math.max(0, Number(faceBox?.x || 0));
  const y = Math.max(0, Number(faceBox?.y || 0));
  const w = Math.max(1, Number(faceBox?.w || 1));
  const h = Math.max(1, Number(faceBox?.h || 1));

  const cx = x + (w / 2);
  const cy = y + (h / 2);
  const side = Math.max(w, h) * (1 + padFraction * 2);

  let left = Math.round(cx - (side / 2));
  let top = Math.round(cy - (side / 2));
  let size = Math.round(side);

  if (size < 64) size = 64;
  if (left < 0) left = 0;
  if (top < 0) top = 0;
  if (left + size > width) size = width - left;
  if (top + size > height) size = Math.min(size, height - top);
  if (size < 32) return null;

  return sharp(buffer)
    .extract({ left, top, width: size, height: size })
    .resize(720, 720, { fit: 'cover' })
    .jpeg({ quality: 90 })
    .toBuffer();
}

function requiredAngleBuckets() {
  return ['any_single_accepted_image'];
}

async function createStudent(req, res) {
  const client = await pool.connect();
  try {
    const { name, roll_no } = req.body;
    if (!name || !roll_no) {
      return res.status(400).json({ error: 'name and roll_no required' });
    }

    const files = req.files || [];
    if (files.length < 1 || files.length > 5) {
      return res.status(400).json({ error: 'Provide between 1 and 5 images' });
    }

    await client.query('BEGIN');
    const created = await client.query(
      `INSERT INTO students (teacher_id, name, roll_no)
       VALUES ($1, $2, $3)
       RETURNING id, teacher_id, name, roll_no, created_at`,
      [Number(req.teacherId), String(name).trim(), String(roll_no).trim()],
    );

    const student = created.rows[0];
    const dir = studentDir(student.id);
    await fs.mkdir(dir, { recursive: true });

    const modelName = process.env.DEEPFACE_MODEL || 'ArcFace';
    const expectedDim = Number(process.env.EMBEDDING_DIM || 512);
    let embeddingCount = 0;
    let acceptedImages = 0;
    const angleBuckets = new Set();
    const qualityFeedback = [];

    for (let i = 0; i < files.length; i += 1) {
      const file = files[i];
      const { buffer } = await resizeToJpeg(file.buffer);
      const fname = `img_${Date.now()}_${i}.jpg`;
      const storage_key = `students/${student.id}/${fname}`;
      const absPath = path.join(dir, fname);
      await fs.writeFile(absPath, buffer);

      await client.query(
        `INSERT INTO student_images (student_id, storage_key, mime)
         VALUES ($1, $2, $3)`,
        [student.id, storage_key, 'image/jpeg'],
      );

      const faces = await extractFacesAndEmbeddings(buffer.toString('base64'));
      const best = pickBestFace(faces);
      if (!best) {
        qualityFeedback.push({
          image_index: i,
          storage_key,
          accepted: false,
          reasons: ['no_face_detected'],
        });
        continue;
      }

      let finalFace = best;
      let quality = best.quality || {};
      let autoCropped = false;
      if (!quality.passed && isOnlyFaceTooSmall(quality)) {
        try {
          const croppedBuffer = await cropAroundFaceJpeg(buffer, best.face_box || {});
          if (croppedBuffer) {
            const croppedFaces = await extractFacesAndEmbeddings(croppedBuffer.toString('base64'));
            const croppedBest = pickBestFace(croppedFaces);
            if (croppedBest?.quality?.passed) {
              finalFace = croppedBest;
              quality = croppedBest.quality || quality;
              autoCropped = true;
            }
          }
        } catch {
          // If crop retry fails, keep original quality failure path.
        }
      }

      if (!quality.passed) {
        if (isOnlyFaceTooSmall(quality)) {
          quality = {
            ...quality,
            passed: true,
            accepted_with_warning: ['face_too_small'],
          };
        } else if (shouldAcceptBlurWarning(quality)) {
          quality = {
            ...quality,
            passed: true,
            accepted_with_warning: ['image_too_blurry_moderate'],
          };
        } else {
          qualityFeedback.push({
            image_index: i,
            storage_key,
            accepted: false,
            reasons: quality.reject_reasons || ['quality_check_failed'],
            quality,
            angle_bucket: best.angle_bucket || 'front',
            auto_cropped: autoCropped,
          });
          continue;
        }
      }

      if (!Array.isArray(finalFace.embedding) || finalFace.embedding.length !== expectedDim) {
        qualityFeedback.push({
          image_index: i,
          storage_key,
          accepted: false,
          reasons: ['embedding_dimension_mismatch'],
        });
        continue;
      }

      await client.query(
        `INSERT INTO student_embeddings (student_id, vector, dim, model, source_storage_key)
         VALUES ($1, $2::vector, $3, $4, $5)`,
        [student.id, `[${finalFace.embedding.join(',')}]`, finalFace.embedding.length, modelName, storage_key],
      );
      embeddingCount += 1;

      // Second embedding via live-style trusted crop (aligns with Android crop_embed path).
      try {
        const liveStyleCrop = await cropAroundFaceJpeg(buffer, finalFace.face_box || {}, 0.18);
        if (liveStyleCrop) {
          const cropFaces = await extractTrustedCropEmbeddings(liveStyleCrop.toString('base64'));
          const cropEmb = cropFaces[0]?.embedding;
          if (Array.isArray(cropEmb) && cropEmb.length === expectedDim) {
            await client.query(
              `INSERT INTO student_embeddings (student_id, vector, dim, model, source_storage_key)
               VALUES ($1, $2::vector, $3, $4, $5)`,
              [
                student.id,
                `[${cropEmb.join(',')}]`,
                cropEmb.length,
                modelName,
                `${storage_key}:live_crop`,
              ],
            );
            embeddingCount += 1;
          }
        }
      } catch {
        // Non-fatal: primary RetinaFace embedding is already stored.
      }

      acceptedImages += 1;
      angleBuckets.add(finalFace.angle_bucket || best.angle_bucket || 'front');
      qualityFeedback.push({
        image_index: i,
        storage_key,
        accepted: true,
        reasons: [],
        quality,
        angle_bucket: finalFace.angle_bucket || best.angle_bucket || 'front',
        auto_cropped: autoCropped,
      });
    }

    if (acceptedImages < 1) {
      await client.query('ROLLBACK');
      await fs.rm(dir, { recursive: true, force: true });
      const reasons = [];
      if (acceptedImages < 1) reasons.push('Need at least 1 accepted image');
      return res.status(400).json({
        error: 'Enrollment quality requirements not met',
        details: {
          accepted_images: acceptedImages,
          required_angles: requiredAngleBuckets(),
          captured_angles: Array.from(angleBuckets.values()),
          missing_angles: [],
          reasons,
          quality_feedback: qualityFeedback,
        },
      });
    }

    await client.query('COMMIT');
    invalidateRosterCache(Number(req.teacherId));

    return res.status(201).json({
      _id: String(student.id),
      id: student.id,
      teacher_id: student.teacher_id,
      name: student.name,
      roll_no: student.roll_no,
      embeddingCount,
      acceptedImages,
      angleCoverage: Array.from(angleBuckets.values()),
      qualityFeedback,
      createdAt: student.created_at,
    });
  } catch (e) {
    await client.query('ROLLBACK');
    if (e.code === '23505') {
      return res.status(409).json({ error: 'roll_no already exists for this teacher' });
    }
    return res.status(500).json({ error: e.message });
  } finally {
    client.release();
  }
}

async function listStudents(req, res) {
  try {
    const page = Math.max(1, parseInt(req.query.page, 10) || 1);
    const limit = Math.min(50, Math.max(1, parseInt(req.query.limit, 10) || 20));
    const offset = (page - 1) * limit;

    const rows = await pool.query(
      `SELECT
          s.id,
          s.name,
          s.roll_no,
          s.created_at,
          COALESCE(
            json_agg(json_build_object('storage_key', si.storage_key, 'mime', si.mime, 'uploaded_at', si.uploaded_at))
            FILTER (WHERE si.id IS NOT NULL),
            '[]'::json
          ) AS images,
          COUNT(DISTINCT se.id)::int AS "embeddingCount"
       FROM students s
       LEFT JOIN student_images si ON si.student_id = s.id
       LEFT JOIN student_embeddings se ON se.student_id = s.id
       WHERE s.teacher_id = $1
       GROUP BY s.id
       ORDER BY s.created_at DESC
       LIMIT $2 OFFSET $3`,
      [Number(req.teacherId), limit, offset],
    );

    const totalRes = await pool.query(
      'SELECT COUNT(*)::int AS total FROM students WHERE teacher_id = $1',
      [Number(req.teacherId)],
    );

    const items = rows.rows.map((r) => ({
      _id: String(r.id),
      id: r.id,
      name: r.name,
      roll_no: r.roll_no,
      images: r.images,
      embeddingCount: r.embeddingCount,
      createdAt: r.created_at,
    }));

    return res.json({ items, page, limit, total: totalRes.rows[0].total });
  } catch (e) {
    return res.status(500).json({ error: e.message });
  }
}

async function getStudent(req, res) {
  try {
    const studentId = Number(req.params.id);
    if (!Number.isFinite(studentId)) return res.status(400).json({ error: 'Invalid student id' });

    const base = await pool.query(
      `SELECT id, teacher_id, name, roll_no, created_at
       FROM students
       WHERE id = $1 AND teacher_id = $2`,
      [studentId, Number(req.teacherId)],
    );
    if (base.rowCount === 0) return res.status(404).json({ error: 'Not found' });

    const [images, embeddings] = await Promise.all([
      pool.query(
        `SELECT storage_key, mime, uploaded_at
         FROM student_images WHERE student_id = $1 ORDER BY id ASC`,
        [studentId],
      ),
      pool.query(
        `SELECT dim, model, source_storage_key, created_at
         FROM student_embeddings WHERE student_id = $1 ORDER BY id ASC`,
        [studentId],
      ),
    ]);

    const s = base.rows[0];
    return res.json({
      _id: String(s.id),
      id: s.id,
      teacher_id: s.teacher_id,
      name: s.name,
      roll_no: s.roll_no,
      images: images.rows,
      embeddings: embeddings.rows,
      createdAt: s.created_at,
    });
  } catch (e) {
    return res.status(500).json({ error: e.message });
  }
}

async function updateStudent(req, res) {
  try {
    const studentId = Number(req.params.id);
    if (!Number.isFinite(studentId)) return res.status(400).json({ error: 'Invalid student id' });

    const { name, roll_no } = req.body || {};
    if (!name || !roll_no) {
      return res.status(400).json({ error: 'name and roll_no required' });
    }

    const updated = await pool.query(
      `UPDATE students
       SET name = $1, roll_no = $2
       WHERE id = $3 AND teacher_id = $4
       RETURNING id, teacher_id, name, roll_no, created_at`,
      [String(name).trim(), String(roll_no).trim(), studentId, Number(req.teacherId)],
    );
    if (updated.rowCount === 0) return res.status(404).json({ error: 'Not found' });

    const s = updated.rows[0];
    const emb = await pool.query(
      'SELECT COUNT(*)::int AS count FROM student_embeddings WHERE student_id = $1',
      [studentId],
    );
    const img = await pool.query(
      'SELECT COUNT(*)::int AS count FROM student_images WHERE student_id = $1',
      [studentId],
    );

    return res.json({
      id: s.id,
      name: s.name,
      roll_no: s.roll_no,
      embeddingCount: emb.rows[0].count,
      imageCount: img.rows[0].count,
      createdAt: s.created_at,
    });
  } catch (e) {
    if (e.code === '23505') {
      return res.status(409).json({ error: 'roll_no already exists for this teacher' });
    }
    return res.status(500).json({ error: e.message });
  }
}

module.exports = { createStudent, listStudents, getStudent, updateStudent };
