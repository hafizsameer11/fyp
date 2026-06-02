const {
  l2Normalize,
  cosineSimilarityNormalized,
  matchOneFace,
  matchFaces,
} = require('../services/recognitionMatcher');

describe('recognitionMatcher', () => {
  test('l2Normalize produces unit vector', () => {
    const v = [3, 4];
    l2Normalize(v);
    expect(v[0]).toBeCloseTo(0.6);
    expect(v[1]).toBeCloseTo(0.8);
  });

  test('cosineSimilarityNormalized is 1 for identical', () => {
    const a = [1, 0, 0];
    l2Normalize(a);
    expect(cosineSimilarityNormalized(a, a)).toBeCloseTo(1);
  });

  test('matchOneFace picks correct roll', () => {
    const probe = [1, 0];
    l2Normalize(probe);
    const s221 = [1, 0];
    const s222 = [0, 1];
    l2Normalize(s221);
    l2Normalize(s222);
    const students = [
      { roll_no: '221981', vectors: [s221] },
      { roll_no: '222000', vectors: [s222] },
    ];
    const m = matchOneFace(probe, students, {
      thresholdBase: 0.3,
      marginMin: 0.01,
      lowQualityBump: 0,
      minQualityScore: 0,
    });
    expect(m.roll_no).toBe('221981');
    expect(m.confidence).toBeGreaterThan(0.99);
  });

  test('matchFaces dedupes by roll_no keeping highest confidence', () => {
    const same = [1, 0, 0];
    const n1 = [...same];
    const n2 = [...same];
    l2Normalize(n1);
    l2Normalize(n2);
    const faces = [
      { embedding: [...same], face_box: { x: 0, y: 0, w: 10, h: 10 }, quality: { score: 0.9 } },
      { embedding: [...same], face_box: { x: 1, y: 1, w: 10, h: 10 }, quality: { score: 0.9 } },
    ];
    const roster = [{ roll_no: '221981', embeddings: [{ vector: n1 }, { vector: n2 }] }];
    const out = matchFaces(faces, roster, { thresholdBase: 0.2, marginMin: 0, lowQualityBump: 0, minQualityScore: 0 });
    expect(out.matches).toHaveLength(1);
    expect(out.matches[0].roll_no).toBe('221981');
  });

  test('margin rule marks ambiguous face unknown', () => {
    const probe = [1, 0, 0];
    const v1 = [1, 0, 0];
    const v2 = [0.99, 0.01, 0];
    l2Normalize(v1);
    l2Normalize(v2);
    const out = matchFaces(
      [{ embedding: probe, quality: { score: 0.9 } }],
      [
        { roll_no: 'A', embeddings: [{ vector: v1 }] },
        { roll_no: 'B', embeddings: [{ vector: v2 }] },
      ],
      { thresholdBase: 0.2, marginMin: 0.02, lowQualityBump: 0, minQualityScore: 0, includeUnknown: true },
    );
    expect(out.matches).toHaveLength(0);
    expect(out.unknown).toHaveLength(1);
  });
});
