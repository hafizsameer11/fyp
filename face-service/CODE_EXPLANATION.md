# Face Service Code Explanation

This document explains each major part of the face service code in detail.

## What this service does

The face service is a Python FastAPI microservice that:

1. Receives a base64 image from backend.
2. Detects one or more faces.
3. Computes an embedding vector for each detected face using DeepFace (ArcFace by default).
4. Returns face metadata (`face_box`, quality metrics, reject reasons, pose bucket) and embedding vectors.

Important: this service **does not perform roster matching**. It only extracts face features. Matching is done in backend.

---

## High-level file roles

- `main.py`: HTTP API layer (routes, auth header check, error mapping).
- `recognition.py`: core inference pipeline (decode -> preprocess -> detect -> dedupe -> quality -> embedding).
- `utils.py`: helper functions for image decoding and quality scoring.

---

## End-to-end request flow

1. Backend calls `POST /extract` (normal mode) or `POST /extract/live` (live mode).
2. `main.py` validates optional internal token.
3. `extract_faces_embeddings(image_b64, live_mode=...)` is called.
4. Base64 is decoded to raw bytes, decoded to OpenCV BGR image.
5. Optional pre-upscaling is applied for small source images.
6. Face detection runs at one or more scales.
7. Duplicate detections are merged/removed by overlap containment.
8. Each remaining face is filtered by minimum face size.
9. Quality metrics are computed (blur, brightness, face ratio, angle).
10. DeepFace `represent()` generates embedding.
11. Response list is returned to backend.

---

## `main.py` detailed explanation

### App setup

- `app = FastAPI(title="FYP Face Service", version="1.0.0")`
  - Creates the web service object.

### Request model

- `ExtractRequest`
  - `image: str`
  - Expects base64-encoded JPEG/PNG payload.

### Internal auth helper

- `_check_token(x_internal_token)`
  - Reads `INTERNAL_TOKEN` from env.
  - If `INTERNAL_TOKEN` is empty, auth is bypassed.
  - If configured, request header must match, otherwise returns HTTP 401.

### Routes

- `GET /health`
  - Simple readiness/liveness endpoint.
  - Returns `{ "ok": true }`.

- `POST /extract`
  - Calls extraction with `live_mode=False`.
  - `ValueError` maps to HTTP 400 (client/image problem).
  - Any other exception maps to HTTP 500 (runtime/model/system error).

- `POST /extract/live`
  - Same logic but `live_mode=True`.
  - Used by low-latency classroom/live path with stricter defaults.

---

## `recognition.py` detailed explanation

### Helper: `_facial_area_to_box`

Normalizes face box structure into:

```json
{ "x": float, "y": float, "w": float, "h": float }
```

Protects pipeline from missing keys and type variance.

### Helpers: `_env_float`, `_env_int`

Safe environment parsing with fallback defaults if env value is missing/invalid.

### `_pre_upscale_if_needed(bgr)`

Purpose: improve detection on low-resolution images.

- Reads:
  - `DETECTION_MIN_WIDTH` (default `1280`)
  - `DETECTION_UPSCALE_FACTOR` (default `2.0`)
- If image width is less than minimum width, image is resized up (cubic interpolation).
- Helps detector find small faces in old-phone or compressed inputs.

### `_extract_faces_for_scale(bgr, detector_backend, scale)`

Purpose: run detector at a specific scale.

Detailed behavior:

1. Optionally resize full frame by `scale`.
2. Write scaled image to a temporary `.jpg` file.
3. Call `DeepFace.extract_faces(...)` with:
   - `detector_backend` (e.g., `retinaface`)
   - `enforce_detection=False` (avoid hard fail when no face)
   - `align=True` (alignment for better embedding consistency)
4. Delete temporary file.
5. Convert box coordinates back to original image scale using inverse factor.

This approach supports multi-scale detection while keeping boxes consistent in original coordinates.

### Geometry helpers

- `_box_area(box)`: area of a box.
- `_intersection_area(a, b)`: overlap area between two boxes.

### `_dedupe_faces(face_objs)`

When running multiple scales, same face can be detected multiple times. This function removes duplicates:

- Sort faces by box area descending.
- For each face, compare with previously kept faces.
- Compute overlap containment ratio:
  - `intersection / min(area_current, area_kept)`
- If ratio >= `DETECTION_DEDUPE_CONTAINMENT` (default `0.72`), treat as duplicate.

Net effect: keep the largest/primary detection for each real face.

### Main function: `extract_faces_embeddings(image_b64, live_mode=False)`

This is the core inference pipeline.

#### 1) Config selection

- `DEEPFACE_MODEL` default: `ArcFace`
- `DETECTOR_BACKEND` default: `retinaface`

#### 2) Input decode and preprocessing

- `decode_base64_image` -> raw bytes
- `bytes_to_bgr` -> OpenCV BGR image
- `mild_preprocess_bgr` -> currently pass-through
- `_pre_upscale_if_needed`

#### 3) Detection scales (normal vs live)

- Normal mode default: `DETECTION_SCALES = "1.0,1.5,2.0"`
- Live mode default: `LIVE_DETECTION_SCALES = "1.0,1.5"`

Live mode is intentionally lighter for speed.

#### 4) Face detection + dedupe

- For each scale, call `_extract_faces_for_scale`.
- Merge all detections.
- Remove duplicates with `_dedupe_faces`.

#### 5) Per-face filtering and conversion

For each detected face:

- Ensure face tensor exists and is `np.ndarray`.
- Convert normalized float image to uint8 when needed.
- Convert/validate face box.
- Enforce minimum box size:
  - live mode: `LIVE_MIN_FACE_PX` default `56`
  - normal mode: `MIN_FACE_PX` default `40`

This is one reason live mode may return `unknown` more often than still capture mode.

#### 6) Small-crop robustness

- If face crop smaller than 112 on any side, resize to `112x112`.
- ArcFace embeddings are generally more stable with this baseline input size.

#### 7) Quality metrics

- `compute_quality_metrics(...)` returns:
  - `score`, `blur`, `brightness`, `contrast`, `face_ratio`
  - `angle_bucket`
  - `passed`, `reject_reasons`

These metrics are used by backend matching logic to adapt confidence requirements.

#### 8) Embedding extraction

Calls:

- `DeepFace.represent(...)` with:
  - `model_name`
  - `detector_backend="skip"` (already detected/cropped)
  - `enforce_detection=False`
  - `normalization` from env (`EMBEDDING_NORMALIZATION`, default `ArcFace`)

If representation exists, append final result object:

- `embedding`
- `face_box`
- `quality`
- `reject_reasons`
- `angle_bucket`

#### 9) Return

Returns list of face result objects; list can be empty.

---

## `utils.py` detailed explanation

### `decode_base64_image(image_b64)`

- Accepts plain base64 or data URL format (`data:image/jpeg;base64,...`).
- Strips prefix if present.
- Decodes to raw image bytes.

### `bytes_to_bgr(image_bytes)`

- Converts bytes into OpenCV BGR image using `cv2.imdecode`.
- Raises `ValueError` if decode fails.
- Standardizes image format for downstream CV pipeline.

### `mild_preprocess_bgr(bgr)`

- Placeholder preprocessing hook.
- Currently pass-through for stability.
- You can later add denoising/equalization carefully here.

### `_env_float(name, default)`

Shared safe env reader for quality thresholds.

### `estimate_angle_bucket(face_box, facial_area, frame_w)`

Rough pose estimation:

1. If eye/nose landmarks are available:
   - Compute nose offset relative to eye midpoint.
   - Bucket as `left`, `front`, or `right`.
2. If landmarks missing:
   - Fallback using horizontal face position in frame.

This is a coarse pose signal for analytics/robust matching heuristics.

### `compute_quality_metrics(face_u8, face_box, frame_shape, facial_area=None)`

Computes quality indicators that explain whether a face crop is reliable.

- Blur via Laplacian variance.
- Brightness via grayscale mean.
- Contrast via grayscale std dev.
- Face size ratio: `face_area / frame_area`.

Threshold env vars:

- `BLUR_MIN` (default `45.0`)
- `BRIGHTNESS_MIN` (default `50.0`)
- `BRIGHTNESS_MAX` (default `210.0`)
- `MIN_FACE_RATIO` (default `0.02`)

Reject reasons are accumulated:

- `image_too_blurry`
- `image_too_dark`
- `image_too_bright`
- `face_too_small`

Composite score in `[0,1]`:

- 45% blur term
- 35% brightness term
- 20% face-size term

Also includes `angle_bucket` from `estimate_angle_bucket`.

### `bgr_to_jpeg_bytes(bgr, quality=90)`

- Utility encoder for BGR -> JPEG bytes.
- Not directly used in main extraction path, but useful for debugging/output helpers.

---

## Live mode vs normal mode (important behavior differences)

Live mode (`/extract/live`) differs intentionally:

1. Fewer detection scales by default (`1.0,1.5`) -> faster but can miss tiny/far faces.
2. Larger minimum face pixel threshold (56 vs 40) -> reduces noisy detections but may skip distant faces.

This improves speed and stability but can increase `unknown` outcomes for borderline faces.

---

## Key environment variables and impact

### Detection/scale

- `DETECTOR_BACKEND`: detector engine used by DeepFace.
- `DETECTION_SCALES`: multi-scale list for normal mode.
- `LIVE_DETECTION_SCALES`: multi-scale list for live mode.
- `DETECTION_MIN_WIDTH`: threshold for pre-upscale.
- `DETECTION_UPSCALE_FACTOR`: upscale factor for small inputs.
- `DETECTION_DEDUPE_CONTAINMENT`: duplicate overlap sensitivity.

### Face size filtering

- `MIN_FACE_PX`: minimum face box edge in normal mode.
- `LIVE_MIN_FACE_PX`: minimum face box edge in live mode.
- `MIN_FACE_RATIO`: minimum relative face area for quality checks.

### Quality gates

- `BLUR_MIN`
- `BRIGHTNESS_MIN`
- `BRIGHTNESS_MAX`

### Embedding/model

- `DEEPFACE_MODEL` (ArcFace default)
- `EMBEDDING_NORMALIZATION`

### Service auth

- `INTERNAL_TOKEN`: optional shared secret expected in `x-internal-token` header.

---

## Common tuning guidance

If live feels too strict (faces become unknown while still images work):

1. Increase live scales, e.g. include `2.0` in `LIVE_DETECTION_SCALES`.
2. Lower `LIVE_MIN_FACE_PX` moderately (e.g., 56 -> 44).
3. Keep quality thresholds realistic for classroom lighting (`BLUR_MIN`, brightness range).
4. Validate changes on moving subjects, not only static snapshots.

If false positives increase, tighten the values back gradually.

---

## Summary

The code is structured cleanly into:

- API entrypoint (`main.py`)
- Inference pipeline (`recognition.py`)
- Reusable image/quality helpers (`utils.py`)

The design is production-friendly: configurable through env vars, explicit quality metadata, and separate live-vs-normal behavior for speed/accuracy trade-offs.
