"""FastAPI biometric microservice. Internal only: called by the Spring Boot backend with X-API-Key."""
from __future__ import annotations

import hmac
import json
import logging
from contextlib import asynccontextmanager
from typing import Optional

import numpy as np
from fastapi import Depends, FastAPI, File, Form, Header, HTTPException, UploadFile
from pydantic import BaseModel

from . import config
from .engine import (
    FaceEngine,
    ImageError,
    best_similarity,
    decode_image,
    enrollment_issue,
    liveness_result,
)

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
log = logging.getLogger("biometric")

ANGLES = {"FRONT", "LEFT", "RIGHT"}
CHALLENGES = {"BLINK", "TURN_LEFT", "TURN_RIGHT"}


@asynccontextmanager
async def lifespan(app: FastAPI):
    if not config.API_KEY:
        raise RuntimeError("INTERNAL_API_KEY must be set")
    app.state.engine = FaceEngine()
    yield


app = FastAPI(title="Biometric Service", version="1.0.0", lifespan=lifespan)


def require_key(x_api_key: Optional[str] = Header(default=None)) -> None:
    if not x_api_key or not hmac.compare_digest(x_api_key.encode(), config.API_KEY.encode()):
        raise HTTPException(status_code=401, detail="Invalid API key")


def engine() -> FaceEngine:
    eng = getattr(app.state, "engine", None)
    if eng is None:
        raise HTTPException(status_code=503, detail="Model not loaded")
    return eng


def read_image(upload: UploadFile):
    data = upload.file.read(config.MAX_IMAGE_BYTES + 1)
    try:
        return decode_image(data)
    except ImageError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc


# ------------------------------------------------------------------------------ models


class Health(BaseModel):
    status: str
    model_loaded: bool
    model: str
    embedding_dim: int
    match_threshold: float


class EmbedResponse(BaseModel):
    accepted: bool
    reason: Optional[str] = None
    embedding: Optional[list[float]] = None
    quality: Optional[dict] = None


class VerifyResponse(BaseModel):
    face_detected: bool
    liveness_passed: bool
    score: float
    reason: Optional[str] = None
    quality: Optional[dict] = None


# ------------------------------------------------------------------------------ routes


@app.get("/health", response_model=Health)
def health() -> Health:
    loaded = getattr(app.state, "engine", None) is not None
    if not loaded:
        raise HTTPException(status_code=503, detail="Model not loaded")
    return Health(status="ok", model_loaded=True, model=config.MODEL_NAME,
                  embedding_dim=config.EMBEDDING_DIM, match_threshold=config.MATCH_THRESHOLD)


@app.post("/v1/embed", response_model=EmbedResponse, dependencies=[Depends(require_key)])
def embed(image: UploadFile = File(...), angle: str = Form(...)) -> EmbedResponse:
    """Enrollment: validate capture quality and pose for one angle and return its 512-D embedding."""
    angle = angle.upper()
    if angle not in ANGLES:
        raise HTTPException(status_code=400, detail="angle must be FRONT, LEFT or RIGHT")
    img = read_image(image)
    info, error = engine().analyze(img)
    del img  # raw pixels are dropped immediately; only the embedding survives
    if info is None:
        return EmbedResponse(accepted=False, reason=error)
    issue = enrollment_issue(info, angle)
    if issue:
        return EmbedResponse(accepted=False, reason=issue, quality=info.quality())
    return EmbedResponse(accepted=True, embedding=[float(x) for x in info.embedding], quality=info.quality())


def parse_embeddings(raw: str) -> list[np.ndarray]:
    try:
        data = json.loads(raw)
        arr = [np.asarray(v, dtype=np.float32) for v in data]
    except (ValueError, TypeError) as exc:
        raise HTTPException(status_code=400, detail="embeddings must be a JSON array of float arrays") from exc
    if not arr or any(a.shape != (config.EMBEDDING_DIM,) or not np.all(np.isfinite(a)) for a in arr):
        raise HTTPException(status_code=400, detail=f"each embedding must have {config.EMBEDDING_DIM} finite values")
    return arr


@app.post("/v1/verify", response_model=VerifyResponse, dependencies=[Depends(require_key)])
def verify(
    frame: UploadFile = File(...),
    challenge_frame: UploadFile = File(...),
    challenge: str = Form(...),
    embeddings: str = Form(...),
) -> VerifyResponse:
    """Check-in: match the live frame against stored embeddings and verify the liveness action."""
    challenge = challenge.upper()
    if challenge not in CHALLENGES:
        raise HTTPException(status_code=400, detail="unknown challenge")
    stored = parse_embeddings(embeddings)
    eng = engine()

    img1 = read_image(frame)
    neutral, err = eng.analyze(img1)
    del img1
    if neutral is None:
        return VerifyResponse(face_detected=False, liveness_passed=False, score=0.0, reason=err)

    score = best_similarity(stored, neutral.embedding)

    img2 = read_image(challenge_frame)
    moved, err2 = eng.analyze(img2)
    del img2
    if moved is None:
        return VerifyResponse(face_detected=True, liveness_passed=False, score=score,
                              reason=f"Challenge frame: {err2}", quality=neutral.quality())

    passed, reason = liveness_result(neutral, moved, challenge)
    log.info("verify challenge=%s liveness=%s score=%.3f", challenge, passed, score)
    return VerifyResponse(face_detected=True, liveness_passed=passed, score=round(score, 5), reason=reason,
                          quality={"neutral": neutral.quality(), "challenge": moved.quality()})
