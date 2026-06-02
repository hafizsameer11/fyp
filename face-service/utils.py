"""Image and quality helpers for the face service."""

from __future__ import annotations

import base64
import os
from typing import Any

import numpy as np


def decode_base64_image(image_b64: str) -> bytes:
    raw = image_b64.strip()
    if "," in raw and raw.startswith("data:"):
        raw = raw.split(",", 1)[1]
    return base64.b64decode(raw)


def bytes_to_bgr(image_bytes: bytes) -> np.ndarray:
    """Decode JPEG/PNG bytes to BGR uint8 ndarray for OpenCV/DeepFace."""
    arr = np.frombuffer(image_bytes, dtype=np.uint8)
    import cv2

    img = cv2.imdecode(arr, cv2.IMREAD_COLOR)
    if img is None:
        raise ValueError("Could not decode image bytes")
    return img


def mild_preprocess_bgr(bgr: np.ndarray) -> np.ndarray:
    """Optional mild contrast; pass-through by default for baseline stability."""
    return bgr


def _env_float(name: str, default: float) -> float:
    try:
        return float(os.environ.get(name, str(default)))
    except ValueError:
        return default


def estimate_angle_bucket(face_box: dict[str, float], facial_area: dict[str, Any] | None, frame_w: int) -> str:
    """Rough pose bucket from landmarks (fallback: face position in frame)."""
    if facial_area and isinstance(facial_area, dict):
        left_eye = facial_area.get("left_eye")
        right_eye = facial_area.get("right_eye")
        nose = facial_area.get("nose")
        if isinstance(left_eye, (list, tuple)) and isinstance(right_eye, (list, tuple)) and isinstance(nose, (list, tuple)):
            lx, _ = float(left_eye[0]), float(left_eye[1])
            rx, _ = float(right_eye[0]), float(right_eye[1])
            nx, _ = float(nose[0]), float(nose[1])
            eye_mid_x = (lx + rx) / 2.0
            eye_width = max(abs(rx - lx), 1e-6)
            yaw_proxy = (nx - eye_mid_x) / eye_width
            if yaw_proxy > 0.12:
                return "right"
            if yaw_proxy < -0.12:
                return "left"
            return "front"

    center_x = face_box.get("x", 0.0) + (face_box.get("w", 0.0) / 2.0)
    norm_offset = (center_x / max(frame_w, 1)) - 0.5
    if norm_offset > 0.18:
        return "right"
    if norm_offset < -0.18:
        return "left"
    return "front"


def compute_quality_metrics(
    face_u8: np.ndarray,
    face_box: dict[str, float],
    frame_shape: tuple[int, int, int],
    facial_area: dict[str, Any] | None = None,
    min_face_ratio_override: float | None = None,
) -> dict[str, Any]:
    import cv2

    blur_min = _env_float("BLUR_MIN", 45.0)
    bright_min = _env_float("BRIGHTNESS_MIN", 50.0)
    bright_max = _env_float("BRIGHTNESS_MAX", 210.0)
    min_face_ratio = (
        float(min_face_ratio_override)
        if min_face_ratio_override is not None
        else _env_float("MIN_FACE_RATIO", 0.02)
    )

    gray = cv2.cvtColor(face_u8, cv2.COLOR_BGR2GRAY)
    blur_score = float(cv2.Laplacian(gray, cv2.CV_64F).var())
    brightness = float(gray.mean())
    contrast = float(gray.std())

    frame_h, frame_w = int(frame_shape[0]), int(frame_shape[1])
    face_area = max(face_box.get("w", 0.0), 0.0) * max(face_box.get("h", 0.0), 0.0)
    frame_area = float(max(frame_h * frame_w, 1))
    face_ratio = float(face_area / frame_area)

    reasons: list[str] = []
    if blur_score < blur_min:
        reasons.append("image_too_blurry")
    if brightness < bright_min:
        reasons.append("image_too_dark")
    if brightness > bright_max:
        reasons.append("image_too_bright")
    if face_ratio < min_face_ratio:
        reasons.append("face_too_small")

    # Composite quality score in [0,1], used for adaptive matching
    blur_term = min(1.0, blur_score / max(blur_min * 2.0, 1.0))
    bright_center = (bright_min + bright_max) / 2.0
    bright_spread = max((bright_max - bright_min) / 2.0, 1.0)
    bright_term = max(0.0, 1.0 - (abs(brightness - bright_center) / bright_spread))
    ratio_term = min(1.0, face_ratio / max(min_face_ratio * 2.0, 1e-6))
    quality_score = float((0.45 * blur_term) + (0.35 * bright_term) + (0.20 * ratio_term))

    angle_bucket = estimate_angle_bucket(face_box, facial_area, frame_w)

    return {
        "score": round(quality_score, 4),
        "blur": round(blur_score, 2),
        "brightness": round(brightness, 2),
        "contrast": round(contrast, 2),
        "face_ratio": round(face_ratio, 4),
        "angle_bucket": angle_bucket,
        "passed": len(reasons) == 0,
        "reject_reasons": reasons,
    }


def bgr_to_jpeg_bytes(bgr: np.ndarray, quality: int = 90) -> bytes:
    import cv2

    ok, buf = cv2.imencode(".jpg", bgr, [int(cv2.IMWRITE_JPEG_QUALITY), quality])
    if not ok:
        raise ValueError("Failed to encode JPEG")
    return buf.tobytes()
