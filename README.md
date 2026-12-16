# Automated Student Attendance (FYP)

Face-recognition attendance for teachers: enroll students with photos, run **live camera** or **class photo** recognition, and store results in PostgreSQL + pgvector.

## Project structure

| Folder | What it does |
|--------|----------------|
| [`backend/`](backend/) | Node.js/Express API: auth (JWT), students, sessions, recognition matching, WebSocket live attendance (`/ws/live-attendance`). |
| [`face-service/`](face-service/) | Python FastAPI + DeepFace (ArcFace + RetinaFace). Detects faces and returns 512-d embeddings. |
| [`teacher-android/`](teacher-android/) | **Primary client** — Kotlin/Compose app: login, enroll, sessions, live camera, class photo. |
| [`teacher-portal/`](teacher-portal/) | Optional React/Vite web UI for laptop demos (same REST API). |
| [`mobile_legacy_js/`](mobile_legacy_js/) | Old Expo prototype — **not used**; kept for reference only. |
| [`docs/`](docs/) | Testing notes and troubleshooting. See [`docs/README.md`](docs/README.md). |

## Quick start (Docker)

1. Copy env and set your Wi‑Fi IP (for phone demos):

```bash
cp .env.example .env
# Edit LAN_HOST=192.168.x.x and JWT_SECRET
```

2. Start the stack:

```bash
docker compose up --build
```

| Service | URL |
|---------|-----|
| Teacher portal | http://localhost:5173 |
| Backend API | http://localhost:4000 |
| Health | http://localhost:4000/health |
| Face service | http://localhost:8000/health |
| PostgreSQL | localhost:5432 |

First `face-service` build downloads large ML deps and can take 15–45+ minutes.

3. Seed a teacher:

```bash
docker compose exec backend npm run seed:teacher
```

- Email: `teacher@example.com`
- Password: `teacher123`

## Android app (phone on same Wi‑Fi)

```bash
cd teacher-android
cp local.properties.example local.properties
# Set sdk.dir=... and teacher.api.base=http://LAN_HOST:4000
./gradlew installDevDebug
```

Full laptop/phone setup: [`SETUP_GUIDE.md`](SETUP_GUIDE.md) · Android API URL: [`teacher-android/ENV_SETUP.md`](teacher-android/ENV_SETUP.md).

## How recognition works

```
Enrollment photos → face-service → embeddings in pgvector
Live camera: ML Kit crops → WebSocket crop_embed → /embed/crop → match
Class photo: wide JPEG → /extract/class-photo → match → attendance_records
```

Enroll each student with **3–5 clear face photos**. Live UI counters `sent↑` / `results↓` should both increase when matching works.

## API overview

| Method | Path | Purpose |
|--------|------|---------|
| POST | `/auth/register`, `/auth/login` | Teacher JWT |
| GET/POST/PATCH | `/students` | Students + multipart enrollment |
| POST | `/sessions`, `/sessions/:id/capture` | Sessions + class photo |
| POST | `/recognize` | One-off image recognition |
| WS | `/ws/live-attendance` | Live crop embed pipeline |
| GET | `/health` | API + DB + face-service status |

## Docs

- [`SETUP_GUIDE.md`](SETUP_GUIDE.md) — new machine / LAN / Android
- [`docs/TESTING.md`](docs/TESTING.md) — manual tests + live troubleshooting
- [`docs/README.md`](docs/README.md) — doc index
- [`face-service/README.md`](face-service/README.md) — Python service setup
