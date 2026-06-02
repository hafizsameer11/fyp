# Manual testing — Stages 1–4

Complete **Stage N** before moving to N+1. Record thresholds and quality metrics in your FYP log:

- `MATCH_THRESHOLD_BASE`
- `MATCH_MARGIN_MIN`
- `MATCH_LOW_QUALITY_BUMP`
- `MATCH_MIN_QUALITY_SCORE`

## Stage 1 — Single student

1. Register/login on teacher portal.
2. Add one student with 3–5 images and include front + at least one side angle (left or right).
3. Ensure enrollment accepts at least 3 images and no missing angle buckets.
4. If strict coverage is required for your experiment, set `ENROLL_REQUIRE_BOTH_SIDES=true` and retry with front/left/right.
5. Run recognize with one clear front photo.
6. **Pass:** correct `roll_no` and no unknown faces for the target.

## Stage 2 — Few students (2–5)

1. Add 2–5 students, each with angle-diverse enrollment images.
2. Capture a group photo.
3. Check debug response from portal recognize screen for `unknown` reasons.
4. **Pass:** all visible students appear once (no duplicate `roll_no`), misses are explainable by low quality.

## Stage 3 — Medium class (10–15)

1. Build an angle matrix sample set:
   - Front
   - 30 degree left/right
   - 45 degree left/right
   - Partial profile
2. Build blur/lighting stress set:
   - Slight blur
   - Heavy blur
   - Low light
   - Backlit/overexposed
3. Tune thresholds:
   - Increase `MATCH_THRESHOLD_BASE` or `MATCH_MARGIN_MIN` if false positives appear.
   - Increase `MATCH_LOW_QUALITY_BUMP` if low-quality matches are unsafe.
4. **Pass:** acceptable FP/FN balance documented with screenshots.

## Stage 4 — Full class (30–40)

1. Measure end-to-end latency and unknown ratio.
2. Ensure low-quality/ambiguous faces are flagged as unknown instead of wrong matches.
3. If slow on CPU, reduce capture resolution or process in batches.
4. **Pass:** end-to-end time and recognition quality meet your supervisor's target.

## Confusion log template

For each stage, keep a table with:

- TP (correct matches)
- FP (wrong matches)
- FN (missed students)
- Unknown (intentionally rejected for safety)
- Main failure reason (`image_too_blurry`, `image_too_dark`, `margin_too_low`, etc.)
