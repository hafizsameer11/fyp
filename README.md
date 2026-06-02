# Automated Student Attendance — Phase 1

Monorepo: **Native Android teacher app** (`teacher-android/`) — **Node.js API** — **Python face service** — **PostgreSQL + pgvector**.

**Setting up on a new laptop?** → [`SETUP_GUIDE.md`](SETUP_GUIDE.md)

**Show one mobile app at viva:** `teacher-android` only (register, enroll students, sessions, live `crop_embed`, class photo). The Expo project (`mobile/`) is an older prototype — do not demo it alongside Android. The web **teacher-portal** is optional for laptop-only demos.

## Why PostgreSQL + pgvector

- Structured relational data for `students`, `attendance_sessions`, and `attendance_records`.
- Native vector storage and similarity operations (`pgvector`) for face embeddings.
- Single database for transactional attendance workflow + embedding persistence.

## Environment variables

### Backend (`backend/.env`)

| Variable | Description |
|----------|-------------|
| `PORT` | API port (default `4000`) |
| `DATABASE_URL` | e.g. `postgres://postgres:postgres@localhost:5432/fyp_attendance` |
| `JWT_SECRET` | Long random string for signing JWTs |
| `JWT_EXPIRES_IN` | e.g. `7d` |
| `PYTHON_SERVICE_URL` | e.g. `http://127.0.0.1:8000` |
| `PYTHON_SERVICE_TOKEN` | Optional shared secret; sent as `X-Internal-Token` |
| `MATCH_THRESHOLD` | Min cosine similarity for a match (default `0.30`) |
| `MAX_IMAGE_MB` | Max upload size (default `8`) |
| `CORS_ORIGIN` | Teacher portal origin, e.g. `http://localhost:5173` |

### Face service (`face-service/.env`)

| Variable | Description |
|----------|-------------|
| `INTERNAL_TOKEN` | Must match `PYTHON_SERVICE_TOKEN` if set |
| `DEEPFACE_MODEL` | Default `ArcFace` (better pose robustness) |
| `DETECTOR_BACKEND` | Default `retinaface` |
| `EMBEDDING_NORMALIZATION` | Default `ArcFace` |

### Teacher portal (`teacher-portal/.env`)

```
VITE_API_URL=http://localhost:4000
```

### Mobile — use Android only for demo

See **Native Android teacher app** below. The `mobile/` Expo folder is not the viva client.

## Run with Docker (recommended)

This starts **PostgreSQL (with pgvector), face service, backend, and teacher portal**:

```bash
docker compose up --build
```

**Face service image:** first build downloads TensorFlow and model deps (~GB). It can take a long time. If `pip` reports a read timeout, run `docker compose build face-service` again (timeouts are increased in `face-service/Dockerfile`).

Endpoints:

- Teacher portal: [http://localhost:5173](http://localhost:5173)
- Backend API: [http://localhost:4000](http://localhost:4000)
- Face service: [http://localhost:8000/health](http://localhost:8000/health)
- PostgreSQL: `localhost:5432`

The backend auto-runs schema initialization on startup (`CREATE EXTENSION vector;` and tables).

## Viva / physical phone on Wi‑Fi (LAN)

1. Find your Mac’s Wi‑Fi IP: `ipconfig getifaddr en0` (e.g. `192.168.1.6`).
2. Copy [`.env.example`](.env.example) to `.env` in the repo root and set `LAN_HOST` to that IP.
3. Restart Docker: `docker compose up --build` (portal and API use `LAN_HOST` for `VITE_API_URL` and `CORS_ORIGIN`).
4. **Phone browser test:** `http://LAN_HOST:4000/health` → `{ "ok": true, "db": "up" }`.
5. **Android** ([`teacher-android/local.properties`](teacher-android/local.properties)):  
   `teacher.api.base=http://LAN_HOST:4000` then rebuild **devDebug**.
6. **Portal from another device:** open `http://LAN_HOST:5173` (Vite listens on all interfaces).

Runbook: [`VIVA_SCRIPT.md`](VIVA_SCRIPT.md). Production roadmap: [`PRODUCTION_ROADMAP.md`](PRODUCTION_ROADMAP.md).

## Native Android teacher app (primary — one app for viva)

Bottom tabs: **Sessions** · **Students** · **Account**. Includes register/login, student enrollment (1–5 photos), live attendance (CameraX + ML Kit + `crop_embed`), and class photo.

```bash
cd teacher-android
# local.properties: sdk.dir=... and teacher.api.base=http://LAN_HOST:4000
./gradlew installDevDebug
```

Install **devDebug** on a physical phone (same Wi‑Fi as Docker host).

Environment & connection test: [`teacher-android/ENV_SETUP.md`](teacher-android/ENV_SETUP.md).

## Local run (without Docker)

1. Start PostgreSQL with pgvector extension enabled.
2. Start face service (`uvicorn main:app --host 127.0.0.1 --port 8000`).
3. Start backend (`npm run dev` in `backend`).
4. Start portal (`npm run dev` in `teacher-portal`).
5. Install **teacher-android** devDebug on your phone (see above).

## Seed one teacher

```bash
cd backend
npm run seed:teacher
```

Defaults:

- Email: `teacher@example.com`
- Password: `teacher123`

Override via env: `SEED_TEACHER_EMAIL`, `SEED_TEACHER_PASSWORD`, `SEED_TEACHER_NAME`.

## API overview

- `POST /auth/register` — register teacher (dev)
- `POST /auth/login` — JWT
- `POST /students` — multipart: `name`, `roll_no`, `images` (1–5 files)
- `GET /students`, `GET /students/:id`, `PATCH /students/:id` (update name, roll no)
- `POST /sessions` — create attendance session
- `POST /sessions/:id/capture` — multipart `image`; runs recognition, saves results
- `POST /recognize` — multipart `image`; returns `[{ roll_no, confidence, face_box }]`

## Recognition quality tips

- During student enrollment, upload 3-5 images including front, slight left/right profile, and different lighting.
- Keep `DETECTOR_BACKEND=retinaface` and `DEEPFACE_MODEL=ArcFace` for better side-angle performance.
- **Class photo** uses relaxed detection/matching (`CAPTURE_MATCH_THRESHOLD` default `0.36`, multi-scale detection).
- **Live camera (Android)** uses `LIVE_MATCH_THRESHOLD` (default `0.40`) and trusted face crops over WebSocket. Top bar shows `sent↑` / `results↓` counters — both should increase when recognition is working.
- If live shows boxes but no labels: rebuild app + `docker compose up --build`, enroll students with embeddings, wait for status `Live` and `joined_session`, hold face steady 3–5s.
- If false positives increase on class photos, raise `CAPTURE_MATCH_THRESHOLD` slightly (e.g. `0.38`). If students are missed, lower `LIVE_MATCH_THRESHOLD` (e.g. `0.36`) or re-enroll with 3–5 clear face photos per student.

## Testing

- Backend unit tests (matcher): `cd backend && npm test`
- Manual stage tests: `docs/TESTING.md`
# fyp
