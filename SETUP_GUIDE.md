# Setup guide — new laptop

Use this when moving the project to **another Mac or PC** for development, viva demo, or testing with a physical Android phone.

**What you get:** Docker runs database + API + face AI + optional web portal. The **teacher-android** app on your phone talks to the API over Wi‑Fi.

---

## 1. Prerequisites

Install on the new laptop:

| Tool | Version / notes |
|------|------------------|
| **Docker Desktop** | Latest; must be running before `docker compose` |
| **Git** (optional) | To clone or pull the repo |
| **Android Studio** | Only if you build/install the phone app on this machine |
| **JDK 17+** | Bundled with Android Studio (Gradle needs 17+, not 11) |

You do **not** need Node or Python installed locally if you use Docker for everything.

**Disk / time:** First `docker compose build` for `face-service` downloads large ML dependencies (can take 15–45+ minutes). Re-run build if it times out.

---

## 2. Get the project on the laptop

**Option A — copy folder**  
Copy the whole `fyp` folder (USB, AirDrop, zip). Do **not** rely on copying `node_modules` or Docker volumes; Docker will rebuild.

**Option B — git**  
```bash
git clone <your-repo-url> fyp
cd fyp
```

---

## 3. Find this laptop’s LAN IP

Phone and laptop must be on the **same Wi‑Fi**. Use the laptop’s **local** IP (e.g. `192.168.x.x`), not a public/WAN IP.

**macOS**
```bash
ipconfig getifaddr en0
```
If empty, try `en1` or check **System Settings → Network → Wi‑Fi → Details**.

**Windows (PowerShell)**
```powershell
(Get-NetIPAddress -AddressFamily IPv4 -InterfaceAlias "Wi-Fi").IPAddress
```
Or `ipconfig` → look under **Wireless LAN adapter Wi-Fi**.

**Linux**
```bash
hostname -I | awk '{print $1}'
```

Example result: `192.168.1.6` — call this **`LAN_HOST`** below.

---

## 4. Root config (Docker)

From the project root (`fyp/`):

```bash
cp .env.example .env
```

Edit `.env`:

```env
LAN_HOST=192.168.1.6
JWT_SECRET=change-me-to-a-long-random-string
PYTHON_SERVICE_TOKEN=
```

Replace `192.168.1.6` with **your** `LAN_HOST` from step 3.

---

## 5. Start all backend services

```bash
cd /path/to/fyp
docker compose up --build
```

Leave this terminal open. Wait until logs show the backend and face-service healthy (no crash loop).

| Service | URL (on laptop) | Purpose |
|---------|------------------|---------|
| Backend API | http://localhost:4000 | REST + WebSocket |
| Health check | http://localhost:4000/health | Must return `"ok": true` |
| Face service | http://localhost:8000/health | Python ArcFace |
| Teacher portal (optional) | http://localhost:5173 | Web UI |
| PostgreSQL | localhost:5432 | DB (Docker internal) |

**From phone browser** (same Wi‑Fi):

```
http://LAN_HOST:4000/health
```

Example: `http://192.168.1.6:4000/health` → `{"ok":true,"db":"up",...}`

If this fails, fix firewall/Wi‑Fi before continuing.

---

## 6. Create a teacher account (first time only)

In a **second terminal** (while Docker is still running):

```bash
cd /path/to/fyp/backend
docker compose exec backend npm run seed:teacher
```

Or if you run backend locally without exec:

```bash
cd backend
npm install
npm run seed:teacher
```

Default login:

- **Email:** `teacher@example.com`
- **Password:** `teacher123`

Override with env vars: `SEED_TEACHER_EMAIL`, `SEED_TEACHER_PASSWORD`, `SEED_TEACHER_NAME`.

You can also **Register** a new teacher from the Android app.

---

## 7. Android app (physical phone)

### 7.1 On the laptop with Android Studio

1. Open Android Studio → **Open** → select folder `fyp/teacher-android`.
2. Wait for Gradle sync (first time can take several minutes).
3. **Gradle JDK:** Settings → Build, Execution, Deployment → Build Tools → Gradle → **Gradle JDK** → **17** or **21** (not 11).
4. Copy config:
   ```bash
   cd teacher-android
   cp local.properties.example local.properties
   ```
5. Edit `teacher-android/local.properties`:

   ```properties
   sdk.dir=/path/to/your/Android/sdk
   teacher.api.base=http://LAN_HOST:4000
   ```

   Examples:
   - macOS SDK: `sdk.dir=/Users/you/Library/Android/sdk`
   - API: `teacher.api.base=http://192.168.1.6:4000` (same `LAN_HOST` as `.env`)

6. **Build variant:** View → Tool Windows → **Build Variants** → app → **devDebug**.
7. Enable **USB debugging** on the phone, connect USB, click **Run** (or `./gradlew installDevDebug` with JDK 17+).

### 7.2 If you build on one laptop and only run Docker on another

- Laptop **A:** runs `docker compose` (set `LAN_HOST` to A’s Wi‑Fi IP).
- Laptop **B:** builds the app; set `teacher.api.base=http://<A's LAN IP>:4000`, install APK on phone.
- Phone must be on the **same Wi‑Fi** as laptop A.

### 7.3 Verify in the app

1. Open app → **Account** → **Test server connection** → should show online/healthy.
2. Login with seeded or registered teacher.
3. **Students** → enroll each student with **3–5 clear face photos**.
4. **Sessions** → create session → **Live camera** → status should reach **Live**; counters `sent↑` and `results↓` should increase.

More detail: [`teacher-android/ENV_SETUP.md`](teacher-android/ENV_SETUP.md)

---

## 8. Optional — web teacher portal

With Docker running:

```
http://LAN_HOST:5173
```

Uses `VITE_API_URL=http://LAN_HOST:4000` from compose. Handy for laptop-only demos; **viva mobile demo** should use **teacher-android** only.

---

## 9. Checklist (quick)

- [ ] Docker Desktop running
- [ ] `.env` has correct `LAN_HOST`
- [ ] `docker compose up --build` healthy
- [ ] `http://LAN_HOST:4000/health` works **on phone browser**
- [ ] Teacher seeded or registered
- [ ] Students enrolled with face photos
- [ ] `local.properties` → `teacher.api.base=http://LAN_HOST:4000`
- [ ] App built as **devDebug** and installed on phone
- [ ] Account → server connection test passes

---

## 10. Troubleshooting

| Problem | What to do |
|---------|------------|
| Phone can’t reach `/health` | Same Wi‑Fi; correct `LAN_HOST`; disable VPN; allow Docker through firewall (Windows). |
| Login fails on phone, works on laptop | `teacher.api.base` still points at old IP — update and **Rebuild** devDebug. |
| Gradle: “requires Java 17” | Android Studio → Gradle JDK → 17+. |
| `face-service` build timeout | Run `docker compose build face-service` again. |
| Live: boxes but no names | Enroll students; wait for **Live** status; hold face 3–5 s; check `sent↑` and `results↓` both increase. |
| `results↓` stays 0 | Backend not reachable from phone; restart `docker compose up --build`. |
| Database empty after move | Normal on new machine — re-seed teacher and re-enroll students. |

---

## 11. Daily commands (after first setup)

```bash
cd /path/to/fyp
docker compose up          # or up --build after code changes
```

```bash
cd teacher-android
./gradlew installDevDebug   # JDK 17+ required
```

Viva talking points: [`VIVA_SCRIPT.md`](VIVA_SCRIPT.md)

---

## 12. Files you must configure (not in git)

| File | Create from | Set |
|------|-------------|-----|
| `fyp/.env` | `.env.example` | `LAN_HOST`, `JWT_SECRET` |
| `teacher-android/local.properties` | `local.properties.example` | `sdk.dir`, `teacher.api.base` |

Do **not** commit `local.properties` or `.env` if they contain machine-specific values.

---

## 13. Port reference

| Port | Service |
|------|---------|
| 4000 | Backend API + WebSocket `/ws/live-attendance` |
| 8000 | Face service |
| 5173 | Teacher portal |
| 5432 | PostgreSQL |

If a port is already in use, stop the other app or change mappings in `docker-compose.yml`.
