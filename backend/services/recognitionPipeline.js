const { resizeToJpeg } = require('../utils/imageResize');
const { extractFacesAndEmbeddings, extractTrustedCropEmbeddings } = require('./pythonClient');
const { matchFaces } = require('./recognitionMatcher');

function boxArea(box = {}) {
  const w = Math.max(0, Number(box.w || 0));
  const h = Math.max(0, Number(box.h || 0));
  return w * h;
}

function intersectionArea(a = {}, b = {}) {
  const ax1 = Number(a.x || 0);
  const ay1 = Number(a.y || 0);
  const ax2 = ax1 + Number(a.w || 0);
  const ay2 = ay1 + Number(a.h || 0);
  const bx1 = Number(b.x || 0);
  const by1 = Number(b.y || 0);
  const bx2 = bx1 + Number(b.w || 0);
  const by2 = by1 + Number(b.h || 0);
  const ix = Math.max(0, Math.min(ax2, bx2) - Math.max(ax1, bx1));
  const iy = Math.max(0, Math.min(ay2, by2) - Math.max(ay1, by1));
  return ix * iy;
}

function dedupeFaces(rawFaces, options = {}) {
  const minFaceRatio = Number(
    options.minFaceRatio
      ?? (options.classPhoto ? process.env.CAPTURE_MIN_FACE_RATIO : null)
      ?? process.env.RECOGNIZE_MIN_FACE_RATIO
      ?? 0.004,
  );
  const dedupeContainment = Number(
    options.dedupeContainment
      ?? (options.classPhoto ? process.env.CAPTURE_DEDUPE_CONTAINMENT : null)
      ?? process.env.RECOGNIZE_DEDUPE_CONTAINMENT
      ?? 0.72,
  );
  const faces = (rawFaces || [])
    .filter((f) => (f?.quality?.face_ratio ?? 0) >= minFaceRatio)
    .map((f) => ({
      ...f,
      __score: Number(f?.quality?.score ?? 0),
      __area: boxArea(f?.face_box),
    }))
    .sort((a, b) => {
      if (b.__score !== a.__score) return b.__score - a.__score;
      return b.__area - a.__area;
    });

  /** @type {Array<any>} */
  const kept = [];
  for (const face of faces) {
    let duplicate = false;
    for (const k of kept) {
      const inter = intersectionArea(face.face_box, k.face_box);
      const minArea = Math.max(1, Math.min(face.__area, k.__area));
      const containment = inter / minArea;
      if (containment >= dedupeContainment) {
        duplicate = true;
        break;
      }
    }
    if (!duplicate) kept.push(face);
  }

  return kept.map(({ __score, __area, ...rest }) => rest);
}

function getMatchOptions(overrides = {}) {
  const classPhoto = Boolean(overrides.classPhoto);
  const liveMode = Boolean(overrides.liveMode);
  const thresholdBase = Number(
    classPhoto
      ? (process.env.CAPTURE_MATCH_THRESHOLD ?? process.env.CAPTURE_MATCH_THRESHOLD_BASE ?? 0.36)
      : liveMode
        ? (process.env.LIVE_MATCH_THRESHOLD ?? process.env.MATCH_THRESHOLD_BASE ?? process.env.MATCH_THRESHOLD ?? 0.42)
        : (process.env.MATCH_THRESHOLD_BASE ?? process.env.MATCH_THRESHOLD ?? 0.3),
  );
  const marginMin = Number(
    classPhoto
      ? (process.env.CAPTURE_MATCH_MARGIN_MIN ?? 0.02)
      : liveMode
        ? (process.env.LIVE_MATCH_MARGIN_MIN ?? process.env.MATCH_MARGIN_MIN ?? 0.03)
        : (process.env.MATCH_MARGIN_MIN ?? 0.04),
  );
  const lowQualityBump = Number(
    classPhoto
      ? (process.env.CAPTURE_MATCH_LOW_QUALITY_BUMP ?? 0.02)
      : (process.env.MATCH_LOW_QUALITY_BUMP ?? 0.03),
  );
  const minQualityScore = Number(
    classPhoto
      ? (process.env.CAPTURE_MATCH_MIN_QUALITY_SCORE ?? 0.45)
      : (process.env.MATCH_MIN_QUALITY_SCORE ?? 0.6),
  );
  return {
    thresholdBase,
    marginMin,
    lowQualityBump,
    minQualityScore,
    rejectFailedQuality: (classPhoto || liveMode) ? false : overrides.rejectFailedQuality !== false,
    includeUnknown: Boolean(overrides.includeUnknown),
    includeDebug: Boolean(overrides.includeDebug),
  };
}

function matchWithRetry(faces, roster, options) {
  const primary = matchFaces(faces, roster, getMatchOptions(options));
  if (!options.classPhoto) return primary;

  const matchedRolls = new Set(primary.matches.map((m) => m.roll_no));
  const retryThreshold = Number(process.env.CAPTURE_MATCH_RETRY_THRESHOLD ?? 0.30);
  const retryOpts = {
    ...getMatchOptions({ ...options, classPhoto: true }),
    thresholdBase: Math.min(getMatchOptions(options).thresholdBase, retryThreshold),
    marginMin: 0.01,
    includeUnknown: true,
    includeDebug: true,
  };
  const retry = matchFaces(faces, roster, retryOpts);

  for (const m of retry.matches) {
    if (!matchedRolls.has(m.roll_no)) {
      primary.matches.push(m);
      matchedRolls.add(m.roll_no);
    } else {
      const idx = primary.matches.findIndex((x) => x.roll_no === m.roll_no);
      if (idx >= 0 && m.confidence > primary.matches[idx].confidence) {
        primary.matches[idx] = m;
      }
    }
  }

  const unknownByReason = (retry.unknown || []).filter((u) => !u.roll_no);
  primary.unknown = unknownByReason;
  if (retry.decisions) primary.decisions = retry.decisions;
  return primary;
}

async function runRecognition(imageBuffer, rosterStudents, options = {}) {
  const classPhoto = Boolean(options.classPhoto);
  const maxDimension = options.liveMode
    ? Number(process.env.LIVE_RECOGNIZE_MAX_DIM || 1600)
    : classPhoto
      ? Number(process.env.CAPTURE_RECOGNIZE_MAX_DIM || 2400)
      : undefined;
  const { buffer } = await resizeToJpeg(imageBuffer, { maxDimension });
  const base64 = buffer.toString('base64');
  const detectedFaces = await extractFacesAndEmbeddings(base64, {
    liveMode: Boolean(options.liveMode),
    classPhotoMode: classPhoto,
  });
  const faces = dedupeFaces(detectedFaces, { classPhoto });
  const roster = rosterStudents.map((s) => ({
    roll_no: s.roll_no,
    embeddings: (s.embeddings || []).map((e) => ({ vector: [...e.vector] })),
  }));
  const matchResult = matchWithRetry(faces, roster, {
    ...options,
    classPhoto,
    includeUnknown: options.includeUnknown ?? classPhoto,
  });
  return { faces, raw_faces_count: detectedFaces.length, ...matchResult };
}

/** Trusted client crop: skip full detection path in Python; still resize JPEG for consistency. */
async function runTrustedCropRecognition(imageBuffer, rosterStudents, options = {}) {
  const maxDim = Number(process.env.TRUSTED_CROP_MAX_DIM || 512);
  const { buffer } = await resizeToJpeg(imageBuffer, { maxDimension: maxDim });
  const base64 = buffer.toString('base64');
  const detectedFaces = await extractTrustedCropEmbeddings(base64);
  const faces = dedupeFaces(detectedFaces);
  const roster = rosterStudents.map((s) => ({
    roll_no: s.roll_no,
    embeddings: (s.embeddings || []).map((e) => ({ vector: [...e.vector] })),
  }));
  const matchResult = matchFaces(faces, roster, getMatchOptions(options));
  return { faces, raw_faces_count: detectedFaces.length, ...matchResult };
}

module.exports = { runRecognition, runTrustedCropRecognition, dedupeFaces, getMatchOptions };
