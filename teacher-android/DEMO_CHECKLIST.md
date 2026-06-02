# Teacher Android — demo checklist (10–15 min)

Use the **dev** build flavor with backend reachable from the device or emulator (`API_BASE` in `app/build.gradle.kts`; emulator defaults to `http://10.0.2.2:4000`).

## Before class

1. Start Postgres, Node backend, and Python `face-service` with the same env as your Expo setup.
2. Enroll at least a few students with embeddings (existing teacher web / mobile flows).
3. Create an attendance session (draft or scheduled) and note its id.

## Live path (native camera)

4. Install **devDebug** APK, open app, sign in as teacher.
5. From **Sessions**, open **Live camera** for the session.
6. Grant camera permission; confirm preview and green tracking boxes appear.
7. Hold the phone steady for **10–15 minutes**; confirm CPU stays reasonable (no runaway heat).
8. Stand toward the **back row** with smaller faces; wait for **unknown** then **present** after server confirms.
9. Partially occlude a face (hand/book); confirm track recovers or unknown clears after occlusion ends.
10. Toggle **Boxes** off (minimal UI) and on again; overlay should match face positions (rotation sanity check).
11. Tap **Stop and back**; confirm session shows **completed** (or equivalent) in backend.

## Class photo path

12. Open **Class photo** for the same or another session; pick one wide JPEG.
13. Confirm server returns success and attendance rows match visible faces.

## Debug expectations

14. If recognition fails, capture **logcat** filtered by `FYP_Teacher` and note any `crop_embed_skipped` / `escalate_skipped` reasons from the server.

## Escalation (phase 2)

15. With very small distant faces, after several weak frames the client may send **`escalate_full`** (full-frame path); confirm at most occasional spikes and no payload over client cap (~2.8 MB JPEG).
