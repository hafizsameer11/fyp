"""FastAPI entrypoint for face embedding extraction."""

from __future__ import annotations

import os

from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

from recognition import embed_trusted_face_crop, extract_faces_embeddings

app = FastAPI(title="FYP Face Service", version="1.0.0")


class ExtractRequest(BaseModel):
    image: str = Field(..., description="Base64-encoded image (JPEG/PNG)")


def _check_token(x_internal_token: str | None) -> None:
    expected = os.environ.get("INTERNAL_TOKEN", "").strip()
    if not expected:
        return
    if not x_internal_token or x_internal_token != expected:
        raise HTTPException(status_code=401, detail="Unauthorized")


@app.get("/health")
def health():
    return {"ok": True}


@app.post("/extract")
def extract(body: ExtractRequest, x_internal_token: str | None = Header(default=None)):
    _check_token(x_internal_token)
    try:
        return extract_faces_embeddings(body.image, live_mode=False)
    except ValueError as e:
        raise HTTPException(status_code=400, detail=str(e)) from e
    except Exception as e:  # noqa: BLE001 — surface model errors
        raise HTTPException(status_code=500, detail=str(e)) from e


@app.post("/extract/class-photo")
def extract_class_photo(body: ExtractRequest, x_internal_token: str | None = Header(default=None)):
    """Wide class photo: more scales, smaller faces, gentler dedupe."""
    _check_token(x_internal_token)
    try:
        return extract_faces_embeddings(body.image, live_mode=False, class_photo_mode=True)
    except ValueError as e:
        raise HTTPException(status_code=400, detail=str(e)) from e
    except Exception as e:  # noqa: BLE001
        raise HTTPException(status_code=500, detail=str(e)) from e


@app.post("/extract/live")
def extract_live(body: ExtractRequest, x_internal_token: str | None = Header(default=None)):
    _check_token(x_internal_token)
    try:
        return extract_faces_embeddings(body.image, live_mode=True)
    except ValueError as e:
        raise HTTPException(status_code=400, detail=str(e)) from e
    except Exception as e:  # noqa: BLE001 — surface model errors
        raise HTTPException(status_code=500, detail=str(e)) from e


@app.post("/embed/crop")
def embed_crop(body: ExtractRequest, x_internal_token: str | None = Header(default=None)):
    """Trusted client face crop: embed only (no full-image multi-scale detection)."""
    _check_token(x_internal_token)
    try:
        return embed_trusted_face_crop(body.image)
    except ValueError as e:
        raise HTTPException(status_code=400, detail=str(e)) from e
    except Exception as e:  # noqa: BLE001
        raise HTTPException(status_code=500, detail=str(e)) from e
