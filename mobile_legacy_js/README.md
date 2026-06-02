# Mobile App (Expo)

This app is the Phase 1 teacher mobile client:

- Login with teacher credentials
- Capture class image from camera
- Pick class image from gallery
- Send image to backend `/recognize`
- Show recognized matches and unknown count

## 1) Configure API URL

Edit `mobile/apiconfig.js` and set `API_BASE_URL`:

- iOS Simulator: `http://localhost:4000`
- Android Emulator: `http://10.0.2.2:4000`
- Physical device (Expo Go): `http://<YOUR_MAC_LAN_IP>:4000` (same Wi‑Fi as phone)

Optional: you can still override via `.env` (`cp .env.example .env` and set `EXPO_PUBLIC_API_URL`) if you prefer env-based config.

Important:

- Phone and backend machine must be on the same Wi-Fi
- Backend port `4000` must be reachable

## 2) Start backend stack

From project root:

```bash
docker compose up -d
```

Verify health:

```bash
docker compose ps
```

## 3) Run mobile app

From `mobile/`:

```bash
npm install
npm start
```

Then open with:

- Expo Go on phone (scan QR)
- `a` for Android emulator
- `i` for iOS simulator

## 4) Login and test

1. Login with seeded teacher credentials
2. Tap `Open camera & recognize` for live capture
3. Tap `Pick photo & recognize` for stored images
4. Check result JSON, including:
   - `totals.matches`
   - `totals.unknown`
   - `decisions` for debug details

## Troubleshooting

- If login fails, verify backend is up and seed user exists.
- If network error appears on phone, switch API URL from `localhost` to LAN IP.
- If camera/gallery permission denied, re-enable from device settings.
