# Production roadmap (post-viva)

Core recognition and attendance persistence are implemented. These items complete a deployable product.

## Security and networking

| Item | Current | Target |
|------|---------|--------|
| TLS / WSS | HTTP / WS on LAN | Reverse proxy (nginx/Caddy) + HTTPS certificates |
| JWT secret | Default in `docker-compose.yml` | Strong random secret via secrets manager |
| Internal ML API | `face-service` port `8000` published | Docker internal network only; no public port |
| `PYTHON_SERVICE_TOKEN` | Often empty | Required in production; validate on every face-service call |
| Static `/files` | Unauthenticated | Signed URLs or auth-gated downloads |

## Android app

| Item | Notes |
|------|--------|
| `prod` flavor `API_BASE` | Set real HTTPS API URL in [`teacher-android/app/build.gradle.kts`](teacher-android/app/build.gradle.kts) |
| Release signing | Play App Signing + upload key |
| R8 / ProGuard | Enable for release; keep ML Kit / Retrofit rules |
| Crash reporting | Wire Firebase Crashlytics or Sentry in [`CrashReporting.kt`](teacher-android/app/src/main/java/com/fyp/teacher/util/CrashReporting.kt) |
| Token refresh / 401 | OkHttp interceptor → logout on expired JWT |

## Backend operations

| Item | Notes |
|------|--------|
| Rate limiting | Protect `/auth/login` and upload endpoints |
| Queue metrics | Log `liveFrameProcessor` skip reasons and queue depth |
| Health checks | Extend `/health` with face-service reachability |
| Backups | Postgres volume snapshots |
| Horizontal scale | Sticky sessions or externalize live state (Redis) for multiple Node instances |

## Product completeness (optional)

- Student edit / delete APIs
- Session delete / archive
- Portal live camera (or document Android-only live path)
- iOS client (out of current scope)

## Compliance

- Privacy policy: face biometrics storage and retention
- Camera permission rationale (Play Console)
- Data export / deletion for teachers and students
