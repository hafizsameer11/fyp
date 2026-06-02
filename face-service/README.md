# Face service (Python + FastAPI + DeepFace)

## Setup

```bash
cd face-service
python3 -m venv .venv
source .venv/bin/activate  # Windows: .venv\Scripts\activate
pip install -r requirements.txt
```

First run downloads model weights (Facenet512 / RetinaFace) — can take several minutes.

## Run

```bash
export INTERNAL_TOKEN=   # optional; must match backend PYTHON_SERVICE_TOKEN
export DEEPFACE_MODEL=Facenet512
export DETECTOR_BACKEND=retinaface
uvicorn main:app --host 127.0.0.1 --port 8000 --reload
```

## API

- `GET /health` — liveness
- `POST /extract` — JSON `{ "image": "<base64>" }` → `[{ "embedding": [...], "face_box": {x,y,w,h} }]`

Optional header: `X-Internal-Token` when `INTERNAL_TOKEN` is set.

## Notes

- CPU inference is slow on first request while TensorFlow initializes.
- If RetinaFace fails to install, try `DETECTOR_BACKEND=opencv` (less accurate).
