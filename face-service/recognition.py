"""Face detection + embedding extraction (no roster matching)."""

from __future__ import annotations

import os
import tempfile
from typing import Any

import numpy as np
from deepface import DeepFace

from utils import (
    bytes_to_bgr,
    compute_quality_metrics,
    decode_base64_image,
    mild_preprocess_bgr,
)


def _facial_area_to_box(fa: dict[str, Any] | None) -> dict[str, float]:
    if not fa:
        return {"x": 0, "y": 0, "w": 0, "h": 0}
    return {
        "x": float(fa.get("x", 0)),
        "y": float(fa.get("y", 0)),
        "w": float(fa.get("w", 0)),
        "h": float(fa.get("h", 0)),
    }


def _env_float(name: str, default: float) -> float:
    try:
        return float(os.environ.get(name, str(default)))
    except ValueError:
        return default


def _env_int(name: str, default: int) -> int:
    try:
        return int(os.environ.get(name, str(default)))
    except ValueError:
        return default


def _pre_upscale_if_needed(bgr: np.ndarray) -> np.ndarray:
    import cv2

    min_width = _env_int("DETECTION_MIN_WIDTH", 1280)
    scale_if_small = _env_float("DETECTION_UPSCALE_FACTOR", 2.0)
    h, w = bgr.shape[:2]
    if w >= min_width:
        return bgr
    factor = max(1.0, scale_if_small)
    return cv2.resize(bgr, (int(w * factor), int(h * factor)), interpolation=cv2.INTER_CUBIC)


def _extract_faces_for_scale(
    bgr: np.ndarray,
    detector_backend: str,
    scale: float,
) -> list[dict[str, Any]]:
    import cv2

    if scale <= 0:
        return []

    if abs(scale - 1.0) < 1e-6:
        scaled = bgr
    else:
        h, w = bgr.shape[:2]
        scaled = cv2.resize(bgr, (int(w * scale), int(h * scale)), interpolation=cv2.INTER_CUBIC)

    with tempfile.NamedTemporaryFile(suffix=".jpg", delete=False) as tmp:
        cv2.imwrite(tmp.name, scaled)
        tmp_path = tmp.name

    try:
        faces = DeepFace.extract_faces(
            img_path=tmp_path,
            detector_backend=detector_backend,
            enforce_detection=False,
            align=True,
        )
    finally:
        try:
            os.unlink(tmp_path)
        except OSError:
            pass

    out: list[dict[str, Any]] = []
    inv = 1.0 / scale
    for face_obj in faces:
        face_box = _facial_area_to_box(face_obj.get("facial_area") if isinstance(face_obj.get("facial_area"), dict) else None)
        face_box["x"] *= inv
        face_box["y"] *= inv
        face_box["w"] *= inv
        face_box["h"] *= inv
        out.append({**face_obj, "facial_area": face_box})
    return out


def _box_area(box: dict[str, float]) -> float:
    return max(0.0, float(box.get("w", 0.0))) * max(0.0, float(box.get("h", 0.0)))


def _intersection_area(a: dict[str, float], b: dict[str, float]) -> float:
    ax1, ay1 = float(a.get("x", 0.0)), float(a.get("y", 0.0))
    bx1, by1 = float(b.get("x", 0.0)), float(b.get("y", 0.0))
    ax2, ay2 = ax1 + float(a.get("w", 0.0)), ay1 + float(a.get("h", 0.0))
    bx2, by2 = bx1 + float(b.get("w", 0.0)), by1 + float(b.get("h", 0.0))
    ix = max(0.0, min(ax2, bx2) - max(ax1, bx1))
    iy = max(0.0, min(ay2, by2) - max(ay1, by1))
    return ix * iy


def _dedupe_faces(face_objs: list[dict[str, Any]], dedupe_containment: float | None = None) -> list[dict[str, Any]]:
    dedupe_containment = dedupe_containment if dedupe_containment is not None else _env_float("DETECTION_DEDUPE_CONTAINMENT", 0.72)
    sorted_faces = sorted(face_objs, key=lambda f: _box_area(_facial_area_to_box(f.get("facial_area"))), reverse=True)
    kept: list[dict[str, Any]] = []
    for cur in sorted_faces:
        cur_box = _facial_area_to_box(cur.get("facial_area") if isinstance(cur.get("facial_area"), dict) else None)
        cur_area = max(1.0, _box_area(cur_box))
        duplicate = False
        for prev in kept:
            prev_box = _facial_area_to_box(prev.get("facial_area") if isinstance(prev.get("facial_area"), dict) else None)
            inter = _intersection_area(cur_box, prev_box)
            min_area = max(1.0, min(cur_area, _box_area(prev_box)))
            if (inter / min_area) >= dedupe_containment:
                duplicate = True
                break
        if not duplicate:
            kept.append(cur)
    return kept


def extract_faces_embeddings(
    image_b64: str,
    live_mode: bool = False,
    class_photo_mode: bool = False,
) -> list[dict[str, Any]]:
    """Returns [{ embedding, face_box, quality, reject_reasons, angle_bucket }, ...]."""
    model_name = os.environ.get("DEEPFACE_MODEL", "ArcFace")
    detector_backend = os.environ.get("DETECTOR_BACKEND", "retinaface")

    raw = decode_base64_image(image_b64)
    bgr = bytes_to_bgr(raw)
    bgr = mild_preprocess_bgr(bgr)
    if class_photo_mode:
        import cv2

        min_width = _env_int("CLASS_PHOTO_MIN_WIDTH", 1600)
        h, w = bgr.shape[:2]
        if max(w, h) < min_width:
            scale = min_width / max(w, h)
            bgr = cv2.resize(bgr, (int(w * scale), int(h * scale)), interpolation=cv2.INTER_CUBIC)
    bgr = _pre_upscale_if_needed(bgr)

    if class_photo_mode:
        scales_csv = os.environ.get("CLASS_PHOTO_DETECTION_SCALES", "1.0,1.25,1.5,2.0,2.5")
    elif live_mode:
        scales_csv = os.environ.get("LIVE_DETECTION_SCALES", "1.0,1.5")
    else:
        scales_csv = os.environ.get("DETECTION_SCALES", "1.0,1.5,2.0")
    scales: list[float] = []
    for x in scales_csv.split(","):
        x = x.strip()
        if not x:
            continue
        try:
            scales.append(float(x))
        except ValueError:
            continue
    if not scales:
        scales = [1.0]

    faces: list[dict[str, Any]] = []
    for scale in scales:
        faces.extend(_extract_faces_for_scale(bgr, detector_backend, scale))
    dedupe_containment = (
        _env_float("CLASS_PHOTO_DEDUPE_CONTAINMENT", 0.55)
        if class_photo_mode
        else _env_float("DETECTION_DEDUPE_CONTAINMENT", 0.72)
    )
    faces = _dedupe_faces(faces, dedupe_containment=dedupe_containment)

    results: list[dict[str, Any]] = []
    if class_photo_mode:
        min_face_px = _env_int("CLASS_PHOTO_MIN_FACE_PX", 28)
    elif live_mode:
        min_face_px = _env_int("LIVE_MIN_FACE_PX", 56)
    else:
        min_face_px = _env_int("MIN_FACE_PX", 40)
    for face_obj in faces:
        face_img = face_obj.get("face")
        if face_img is None:
            continue
        if isinstance(face_img, np.ndarray):
            if face_img.dtype != np.uint8:
                face_u8 = (np.clip(face_img, 0, 1) * 255).astype(np.uint8)
            else:
                face_u8 = face_img
        else:
            continue

        fa = face_obj.get("facial_area")
        fa_dict = fa if isinstance(fa, dict) else None
        face_box = _facial_area_to_box(fa_dict)
        if face_box["w"] < min_face_px or face_box["h"] < min_face_px:
            continue

        # Keep ArcFace input robust for smaller crops.
        import cv2
        fh, fw = face_u8.shape[:2]
        if min(fh, fw) < 112:
            face_u8 = cv2.resize(face_u8, (112, 112), interpolation=cv2.INTER_CUBIC)

        quality = compute_quality_metrics(
            face_u8,
            face_box,
            bgr.shape,
            fa_dict,
            min_face_ratio_override=(
                _env_float("CLASS_PHOTO_MIN_FACE_RATIO", 0.006) if class_photo_mode else None
            ),
        )

        normalization = os.environ.get("EMBEDDING_NORMALIZATION", "ArcFace")
        reps = DeepFace.represent(
            img_path=face_u8,
            model_name=model_name,
            enforce_detection=False,
            detector_backend="skip",
            normalization=normalization,
        )
        if not reps:
            continue
        emb = reps[0].get("embedding")
        if emb is None:
            continue

        results.append(
            {
                "embedding": [float(x) for x in emb],
                "face_box": face_box,
                "quality": quality,
                "reject_reasons": quality.get("reject_reasons", []),
                "angle_bucket": quality.get("angle_bucket", "front"),
            }
        )

    return results


def embed_trusted_face_crop(image_b64: str) -> list[dict[str, Any]]:
    """
    Trusted face chip from client (already cropped). Skip multi-scale RetinaFace detection;
    run ArcFace directly on the crop for low latency live attendance.
    """
    model_name = os.environ.get("DEEPFACE_MODEL", "ArcFace")
    raw = decode_base64_image(image_b64)
    bgr = bytes_to_bgr(raw)
    bgr = mild_preprocess_bgr(bgr)
    import cv2

    fh, fw = bgr.shape[:2]
    if min(fh, fw) < 1:
        return []
    face_u8 = bgr
    if min(fh, fw) < 112:
        face_u8 = cv2.resize(face_u8, (112, 112), interpolation=cv2.INTER_CUBIC)
    fh2, fw2 = face_u8.shape[:2]
    face_box = {"x": 0.0, "y": 0.0, "w": float(fw2), "h": float(fh2)}
    quality = compute_quality_metrics(face_u8, face_box, face_u8.shape, None)
    normalization = os.environ.get("EMBEDDING_NORMALIZATION", "ArcFace")
    reps = DeepFace.represent(
        img_path=face_u8,
        model_name=model_name,
        enforce_detection=False,
        detector_backend="skip",
        normalization=normalization,
    )
    if not reps:
        return []
    emb = reps[0].get("embedding")
    if emb is None:
        return []
    return [
        {
            "embedding": [float(x) for x in emb],
            "face_box": face_box,
            "quality": quality,
            "reject_reasons": quality.get("reject_reasons", []),
            "angle_bucket": quality.get("angle_bucket", "front"),
        }
    ]
