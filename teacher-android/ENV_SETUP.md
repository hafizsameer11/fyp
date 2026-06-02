# Teacher Android — environment setup

## Quick start (physical phone + Docker)

1. Find your Mac LAN IP:
   ```bash
   ipconfig getifaddr en0
   ```
2. Copy `local.properties.example` → `local.properties` (if missing).
3. Set:
   ```properties
   sdk.dir=/path/to/Android/sdk
   teacher.api.base=http://YOUR_LAN_IP:4000
   ```
4. On the phone browser, open `http://YOUR_LAN_IP:4000/health` — must show `{"ok":true,...}`.
5. In Android Studio: **Build → Select Build Variant → `devDebug`** → Run on device.

## Build variants

| Variant | API URL | Cleartext HTTP |
|---------|---------|----------------|
| `devDebug` | `teacher.api.base` from `local.properties` | Yes (LAN) |
| `prodRelease` | `https://your-api.example.com` in `build.gradle.kts` | No |

## In-app connection test

**Account** tab → **Test server connection** pings `/health` using the same base URL as the app.

## Live attendance

1. Enroll students with 3+ face photos each (Students tab).
2. Start a session → **Live camera**.
3. Wait for top status: `Authenticated` → `Live`.
4. Counters: `sent↑` (crops to server) and `results↓` (server replies) should both increase.
5. Face labels: green = recognized, amber = unknown / no match.

If `sent↑` grows but `results↓` stays 0: run `docker compose up --build` on the Mac and confirm `LAN_HOST` / `teacher.api.base` match.

## Troubleshooting

- **Login works on laptop, not phone:** Wrong IP or phone not on same Wi‑Fi.
- **After changing `teacher.api.base`:** Rebuild **devDebug** (Build → Rebuild Project).
- **Gradle Java error:** Use JDK 17+ in Android Studio (Gradle JDK setting).
