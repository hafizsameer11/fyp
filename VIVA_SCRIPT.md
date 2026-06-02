# Viva demo script (~8 minutes)

Replace `LAN_HOST` with your Mac Wi‑Fi IP (`ipconfig getifaddr en0`).

## One mobile app only

Use **`teacher-android`** (native Kotlin) — not Expo. Everything (register, enroll, sessions, live AI, class photo) runs in this single app.

## Before you enter the room

```bash
cd /path/to/fyp
cp .env.example .env   # set LAN_HOST=192.168.x.x
docker compose up --build
cd backend && npm run seed:teacher   # if no account yet
```

- Phone browser: `http://LAN_HOST:4000/health` → `{ "ok": true, "db": "up" }`.
- Android: `teacher.api.base=http://LAN_HOST:4000` in `teacher-android/local.properties`, install **devDebug** from Android Studio.

## Demo flow (all on one Android app)

| Step | Where | What to show |
|------|--------|----------------|
| 1 | Slide | Architecture: Android → Node → Python ArcFace → pgvector |
| 2 | Android | **Register** or login → **Students** tab → **Enroll** 3–5 photos per student |
| 3 | Android | **Sessions** tab → create session → **Live camera** → face boxes + names |
| 4 | Android | **Stop** live → **Session details** (present + absent) |
| 5 | Android | Optional **Class photo** (camera or gallery) |
| 6 | Closing | Production roadmap ([`PRODUCTION_ROADMAP.md`](PRODUCTION_ROADMAP.md)) |

## If something fails

- **Login fails:** wrong IP — use LAN `192.168.x.x`, not public WAN IP.
- **No matches:** enroll students first; check embedding count on Students tab.
- **Rebuild** after changing `teacher.api.base` in `local.properties`.

## One-liner for examiners

“We use one native Android teacher app with CameraX and ML Kit for live tracking; quality-gated crops go over WebSocket to Node, Python embeds with ArcFace, and PostgreSQL pgvector matches enrolled students.”
