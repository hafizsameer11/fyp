/**
 * L2-normalize vector in place; returns same array for chaining.
 * @param {number[]} v
 */
function l2Normalize(v) {
  let sum = 0;
  for (let i = 0; i < v.length; i += 1) sum += v[i] * v[i];
  const n = Math.sqrt(sum) || 1;
  for (let i = 0; i < v.length; i += 1) v[i] /= n;
  return v;
}

/**
 * Cosine similarity for two L2-normalized vectors = dot product.
 * @param {number[]} a
 * @param {number[]} b
 */
function cosineSimilarityNormalized(a, b) {
  if (a.length !== b.length) return 0;
  let d = 0;
  for (let i = 0; i < a.length; i += 1) d += a[i] * b[i];
  return d;
}

function thresholdForQuality(baseThreshold, quality, lowQualityBump, minQualityScore) {
  const score = quality?.score;
  if (typeof score === 'number' && score < minQualityScore) {
    return baseThreshold + lowQualityBump;
  }
  return baseThreshold;
}

function onlyFaceTooSmall(quality) {
  const reasons = Array.isArray(quality?.reject_reasons) ? quality.reject_reasons : [];
  return reasons.length > 0 && reasons.every((r) => r === 'face_too_small');
}

/**
 * @param {number[]} probeNormalized
 * @param {Array<{ roll_no: string, vectors: number[][] }>} students
 * @param {{ thresholdBase: number, marginMin: number, lowQualityBump: number, minQualityScore: number }} options
 * @param {{ score?: number }} [quality]
 */
function matchOneFace(probeNormalized, students, options, quality) {
  let bestRoll = null;
  let bestScore = -1;
  let secondBestScore = -1;

  for (const s of students) {
    for (const vec of s.vectors) {
      const sim = cosineSimilarityNormalized(probeNormalized, vec);
      if (sim > bestScore) {
        secondBestScore = bestScore;
        bestScore = sim;
        bestRoll = s.roll_no;
      } else if (sim > secondBestScore) {
        secondBestScore = sim;
      }
    }
  }

  const dynamicThreshold = thresholdForQuality(
    options.thresholdBase,
    quality,
    options.lowQualityBump,
    options.minQualityScore,
  );
  const margin = bestScore - Math.max(0, secondBestScore);

  if (bestRoll === null || bestScore < dynamicThreshold) {
    return {
      roll_no: null,
      confidence: Math.max(0, bestScore),
      second_best: Math.max(0, secondBestScore),
      margin,
      threshold_used: dynamicThreshold,
      reason: 'below_threshold',
    };
  }

  if (margin < options.marginMin) {
    return {
      roll_no: null,
      confidence: bestScore,
      second_best: Math.max(0, secondBestScore),
      margin,
      threshold_used: dynamicThreshold,
      reason: 'margin_too_low',
    };
  }

  return {
    roll_no: bestRoll,
    confidence: bestScore,
    second_best: Math.max(0, secondBestScore),
    margin,
    threshold_used: dynamicThreshold,
  };
}

function normalizeOptions(thresholdOrOptions) {
  if (typeof thresholdOrOptions === 'number') {
    return {
      thresholdBase: thresholdOrOptions,
      marginMin: 0,
      lowQualityBump: 0,
      minQualityScore: 0,
      includeUnknown: false,
      includeDebug: false,
    };
  }
  const o = thresholdOrOptions || {};
  return {
    thresholdBase: Number(o.thresholdBase ?? o.threshold ?? 0.3),
    marginMin: Number(o.marginMin ?? 0.04),
    lowQualityBump: Number(o.lowQualityBump ?? 0.03),
    minQualityScore: Number(o.minQualityScore ?? 0.6),
    rejectFailedQuality: o.rejectFailedQuality !== false,
    includeUnknown: Boolean(o.includeUnknown),
    includeDebug: Boolean(o.includeDebug),
  };
}

/**
 * @param {Array<{ embedding: number[], face_box?: object, quality?: { score?: number, passed?: boolean, reject_reasons?: string[] } }>} faces
 * @param {Array<{ roll_no: string, embeddings: { vector: number[] }[] }>} rosterStudents
 * @param {number | { thresholdBase: number, marginMin?: number, lowQualityBump?: number, minQualityScore?: number, includeUnknown?: boolean, includeDebug?: boolean }} thresholdOrOptions
 * @returns {{ matches: Array<{ roll_no: string, confidence: number, face_box?: object, quality?: object }>, unknown: Array<{ confidence: number, reason: string, face_box?: object, quality?: object }>, decisions?: Array<object> }}
 */
function matchFaces(faces, rosterStudents, thresholdOrOptions) {
  const options = normalizeOptions(thresholdOrOptions);
  const students = rosterStudents
    .map((st) => ({
      roll_no: st.roll_no,
      vectors: (st.embeddings || []).map((e) => {
        const copy = [...e.vector];
        return l2Normalize(copy);
      }),
    }))
    .filter((s) => s.vectors.length > 0);

  const raw = faces.map((f) => {
    const smallFaceOnly = onlyFaceTooSmall(f.quality);
    if (options.rejectFailedQuality && f.quality && f.quality.passed === false && !smallFaceOnly) {
      return {
        roll_no: null,
        confidence: 0,
        second_best: 0,
        margin: 0,
        threshold_used: options.thresholdBase,
        reason: 'quality_rejected',
        face_box: f.face_box,
        quality: f.quality,
      };
    }
    const probe = [...f.embedding];
    l2Normalize(probe);
    const m = matchOneFace(probe, students, options, f.quality);
    return {
      ...m,
      face_box: f.face_box,
      quality: f.quality,
    };
  });

  /** @type {Map<string, { roll_no: string, confidence: number, face_box?: object, quality?: object }>} */
  const byRoll = new Map();
  /** @type {Array<{ confidence: number, reason: string, face_box?: object, quality?: object }>} */
  const unknown = [];

  for (const row of raw) {
    if (!row.roll_no) {
      if (options.includeUnknown) {
        unknown.push({
          confidence: row.confidence,
          reason: row.reason || 'unknown',
          face_box: row.face_box,
          quality: row.quality,
        });
      }
      continue;
    }
    const prev = byRoll.get(row.roll_no);
    if (!prev || row.confidence > prev.confidence) {
      byRoll.set(row.roll_no, {
        roll_no: row.roll_no,
        confidence: row.confidence,
        face_box: row.face_box,
        quality: row.quality,
      });
    }
  }

  const matches = Array.from(byRoll.values());
  if (options.includeDebug) {
    return { matches, unknown, decisions: raw };
  }
  return { matches, unknown };
}

module.exports = {
  l2Normalize,
  cosineSimilarityNormalized,
  matchOneFace,
  matchFaces,
};
