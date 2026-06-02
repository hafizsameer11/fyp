# Current System Setup and AI Model Recommendation

## 1) Current Project Structure

The current Phase 1 system is organized as a modular pipeline:

`React Native App` -> `Node.js Backend API` -> `Python Face Service` -> `PostgreSQL + pgvector`

### Main folders

- `backend/`
  - Express API
  - JWT auth
  - Student/session APIs
  - Matching logic (cosine + quality-aware rules)
  - PostgreSQL schema initialization
- `face-service/`
  - FastAPI service
  - Face detection + embedding extraction
  - Quality checks (blur, brightness, face ratio, angle bucket)
- `teacher-portal/`
  - Web UI for teacher login, student enrollment, sessions, recognition checks
- `mobile/`
  - React Native app for login, capture/upload, result display
- `docs/`
  - Testing and setup documentation

## 2) Backend Setup (Node + Express + PostgreSQL)

### Database

- Database: PostgreSQL
- Extension: `pgvector`
- Core tables:
  - `teachers`
  - `students`
  - `student_images`
  - `student_embeddings` (`vector(512)`)
  - `attendance_sessions`
  - `attendance_records`

### Key backend behavior

- Enrollment stores:
  - image references
  - embedding vectors
- Enrollment now enforces quality:
  - minimum accepted enrollment images
  - angle diversity (front/left/right)
- Recognition now supports:
  - threshold-based matching
  - second-best margin checks
  - low-quality adaptive strictness
  - unknown/uncertain face handling

## 3) Face Service Setup (Python + DeepFace)

### Current default model stack

- Detector: `retinaface`
- Embedding model: `ArcFace`
- Normalization: `ArcFace`

### Quality checks currently included

For each detected face, service computes quality metadata:

- blur score (Laplacian variance)
- brightness and contrast
- face-size ratio in frame
- angle bucket estimate (front/left/right)
- pass/fail with reject reasons

This output is used by backend during both enrollment and recognition decisions.

## 4) Teacher Seeder (for quick testing)

Seeder command:

```bash
cd backend
npm run seed:teacher
```

Default account:

- email: `teacher@example.com`
- password: `teacher123`

Optional override envs:

- `SEED_TEACHER_EMAIL`
- `SEED_TEACHER_PASSWORD`
- `SEED_TEACHER_NAME`

## 5) Docker Setup (Current)

Run full stack:

```bash
docker compose up --build
```

Services:

- `postgres` (with pgvector)
- `face-service`
- `backend`
- `teacher-portal`

Notes:

- first face-service build can be long (TensorFlow/dependencies)
- if network timeout occurs during image build, rerun build

## 6) Environment Knobs for Tuning

### Backend (`backend/.env`)

- `MATCH_THRESHOLD`
- `MATCH_THRESHOLD_BASE`
- `MATCH_MARGIN_MIN`
- `MATCH_LOW_QUALITY_BUMP`
- `MATCH_MIN_QUALITY_SCORE`
- `EMBEDDING_DIM`

### Face service (`face-service/.env`)

- `DEEPFACE_MODEL`
- `DETECTOR_BACKEND`
- `EMBEDDING_NORMALIZATION`
- `BLUR_MIN`
- `BRIGHTNESS_MIN`
- `BRIGHTNESS_MAX`
- `MIN_FACE_RATIO`

## 7) Recommended AI Model Strategy (Final Recommendation)

For your current project goals (balanced accuracy + CPU practicality), use this strategy:

1. **Primary (recommended):**
   - `ArcFace + RetinaFace`
   - Best for pose/side-angle robustness and identity quality

2. **Fallback 1 (if CPU latency is high):**
   - `Facenet512 + RetinaFace`
   - Better speed/accuracy balance

3. **Fallback 2 (if hardware is very limited):**
   - `GhostFaceNet + RetinaFace`
   - Faster but lower peak accuracy

### Why this is recommended

- Your use-case needs robust matching under classroom angle/lighting variations
- Open-source models are sufficient for this FYP if enrollment quality + threshold tuning are enforced
- System-level safeguards (quality gates + margin checks + unknown handling) matter as much as model choice

## 8) Practical Rules for Reliable Results

- Enroll each student with 3-5 diverse photos (front, left, right)
- Reject blurry/small/dark faces during enrollment
- Keep uncertain faces as `unknown` instead of forcing a match
- Tune thresholds using your own classroom test set and confusion log

---

If needed, this document can be converted into a formal FYP report chapter format (Problem, Design, Implementation, Evaluation, Conclusion) directly.
