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

## Live camera (Android) — troubleshooting

### Preconditions

1. `docker compose up` healthy: `GET http://localhost:4000/health` → `db: up`, `face_service: up`.
2. Students enrolled with **3–5 photos** each (re-enroll after embedding pipeline changes).
3. Phone on same Wi‑Fi; `teacher.api.base=http://<LAN_IP>:4000` in `teacher-android/local.properties`; **devDebug** rebuild.
4. Open **Live camera** for a session; status must reach **Live** and `joined_session`.

### UI counters

| Counter | Meaning |
|---------|---------|
| `sent↑` | Server accepted `crop_embed` (not rate-limited) |
| `results↓` | `live_result` messages received |

Both should increase within ~5–10s when pointing at an enrolled face. If `sent↑` stays 0 → WS/auth/session issue. If `sent↑` rises but `results↓` stays 0 → backend/face-service/empty roster.

### Common `track_updates` reasons

| Reason | Fix |
|--------|-----|
| `below_threshold` | Lower `LIVE_MATCH_THRESHOLD` (default 0.36 in `.env`) |
| `margin_too_low` | Lower `LIVE_MATCH_MARGIN_MIN` (default 0.02) |
| `no_enrolled_students` | Enroll students; check teacher account matches session |
| `no_face_in_crop` | Hold face steady; improve lighting; check ML Kit box size |
| `recognition_error` | Check `docker compose logs backend face-service` |

### Backend logs

```bash
docker compose logs -f backend
```

Look for `crop_embed_skipped`, `crop_embed_rate_limited`, `[live] processFrame`. Set `LIVE_DEBUG_LOG=1` on backend for per-frame match logs.

### Class photo

1. Use a wide, well-lit JPEG; wait for processing (CPU may take 30–120s on first run).
2. Tune `CAPTURE_MATCH_THRESHOLD` (default 0.34) and `CAPTURE_MIN_FACE_RATIO` (0.0015, aligned with face-service).
3. Portal **Recognize** uses stricter `MATCH_THRESHOLD` (0.48) — not the same as live/class capture.

### Key env vars (root `.env` → docker compose)

- `LIVE_MATCH_THRESHOLD`, `LIVE_MATCH_MARGIN_MIN`, `MATCH_MIN_QUALITY_SCORE`
- `LIVE_CROP_EMBED_MIN_GAP_MS` (server; Android `BuildConfig.LIVE_CROP_EMBED_MIN_GAP_MS` should match, default 1200)
- `CAPTURE_MATCH_THRESHOLD`, `CAPTURE_MIN_FACE_RATIO`
