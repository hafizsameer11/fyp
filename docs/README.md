# Documentation

| File | Purpose |
|------|---------|
| [`TESTING.md`](TESTING.md) | Manual recognition stages + live camera / class-photo troubleshooting |
| [`../SETUP_GUIDE.md`](../SETUP_GUIDE.md) | Full setup on a new laptop (Docker, LAN IP, Android) |
| [`../README.md`](../README.md) | Project overview, folders, quick start |
| [`../teacher-android/ENV_SETUP.md`](../teacher-android/ENV_SETUP.md) | Android `API_BASE` / connection checks |
| [`../face-service/README.md`](../face-service/README.md) | Face service local run and endpoints |

## Architecture (short)

- **teacher-android** or **teacher-portal** → **backend** (Node) → **face-service** (Python) → embeddings matched against **PostgreSQL + pgvector**.
- Live attendance uses WebSocket `crop_embed` (client face crops), not a video-file upload.
