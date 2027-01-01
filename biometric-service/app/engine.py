"""Face analysis built on InsightFace (RetinaFace/SCRFD detector + ArcFace w600k_r50, 512-D).

Images are decoded from bytes in memory and never written to disk or logged. Only embeddings and
scalar quality numbers leave this module.

Geometry conventions (frames must NOT be mirrored; the browser mirrors only the preview):
  yaw_ratio = (nose_x - mid_eye_x) / eye_distance, in image coordinates.
  Turning the head toward the user's own LEFT moves the nose toward the right of the image, so
  yaw_ratio > 0 means "turned to the user's left" and yaw_ratio < 0 means "turned to the user's right".
"""
from __future__ import annotations

import io
import logging
from dataclasses import dataclass
from typing import Optional

import cv2
import numpy as np
from PIL import Image

from . import config

log = logging.getLogger("biometric.engine")


class ImageError(ValueError):
    """The uploaded bytes are not a usable image."""


@dataclass
class FaceInfo:
    det_score: float
    width: float
    blur: float
    brightness: float
    yaw_ratio: float
    eye_openness: float
    embedding: np.ndarray  # L2-normalised, shape (512,)

    def quality(self) -> dict:
        return {
            "det_score": round(self.det_score, 3),
            "face_width_px": round(self.width, 1),
            "blur": round(self.blur, 1),
            "brightness": round(self.brightness, 1),
            "yaw_ratio": round(self.yaw_ratio, 3),
            "eye_openness": round(self.eye_openness, 3),
        }


def decode_image(data: bytes) -> np.ndarray:
    """Decode JPEG/PNG bytes to a BGR array, enforcing size limits before the full decode."""
    if not data or len(data) > config.MAX_IMAGE_BYTES:
        raise ImageError("Image is empty or larger than 2 MB")
    try:
        with Image.open(io.BytesIO(data)) as probe:
            w, h = probe.size
            fmt = (probe.format or "").upper()
    except Exception as exc:  # noqa: BLE001 - any parser failure means unusable input
        raise ImageError("Unsupported or corrupt image") from exc
    if fmt not in ("JPEG", "PNG"):
        raise ImageError("Only JPEG and PNG images are accepted")
    if max(w, h) > config.MAX_IMAGE_SIDE_PX or min(w, h) < config.MIN_IMAGE_SIDE_PX:
        raise ImageError("Image dimensions are out of range")

    img = cv2.imdecode(np.frombuffer(data, dtype=np.uint8), cv2.IMREAD_COLOR)
    if img is None:
        raise ImageError("Image could not be decoded")
    longest = max(img.shape[:2])
    if longest > config.MAX_DIM:
        scale = config.MAX_DIM / longest
        img = cv2.resize(img, None, fx=scale, fy=scale, interpolation=cv2.INTER_AREA)
    return img


def _area(bbox) -> float:
    return max(0.0, float(bbox[2] - bbox[0])) * max(0.0, float(bbox[3] - bbox[1]))


def yaw_ratio_from_kps(kps: np.ndarray) -> float:
    """kps order: left eye, right eye, nose, mouth-left, mouth-right (image coordinates)."""
    eye_dist = float(abs(kps[1][0] - kps[0][0]))
    if eye_dist < 1e-6:
        return 0.0
    mid_x = (float(kps[0][0]) + float(kps[1][0])) / 2.0
    return (float(kps[2][0]) - mid_x) / eye_dist


def eye_openness_from_landmarks(lm106: np.ndarray) -> float:
    """Height/width of the bounding box of each eye's landmark group, averaged over both eyes.

    Uses the two 10-point eye groups of InsightFace's 106-point model (indices 33-42 and 87-96).
    Roughly 0.25-0.40 for open eyes and below 0.15 for closed eyes. Bounding-box based on purpose, so
    it does not depend on the order of points inside a group.
    """
    values = []
    for lo, hi in ((33, 43), (87, 97)):
        pts = lm106[lo:hi]
        width = float(np.ptp(pts[:, 0]))
        height = float(np.ptp(pts[:, 1]))
        if width > 1e-6:
            values.append(height / width)
    return float(np.mean(values)) if values else 0.0


class FaceEngine:
    def __init__(self) -> None:
        from insightface.app import FaceAnalysis  # imported lazily so tests can run without the model

        self._app = FaceAnalysis(
            name=config.MODEL_NAME,
            allowed_modules=["detection", "recognition", "landmark_2d_106"],
            providers=["CPUExecutionProvider"],
        )
        self._app.prepare(ctx_id=-1, det_size=(640, 640), det_thresh=0.5)
        log.info("InsightFace model '%s' loaded", config.MODEL_NAME)

    def analyze(self, img: np.ndarray) -> tuple[Optional[FaceInfo], Optional[str]]:
        """Returns (face, None) or (None, error_code). error_code is a short human-readable reason."""
        faces = self._app.get(img)
        if not faces:
            return None, "No face detected"
        faces = sorted(faces, key=lambda f: _area(f.bbox), reverse=True)
        main = faces[0]
        if len(faces) > 1 and _area(faces[1].bbox) >= config.MULTI_FACE_RATIO * _area(main.bbox):
            return None, "More than one face in the frame"
        if float(main.det_score) < config.MIN_DET_SCORE:
            return None, "Face not clear enough"

        h, w = img.shape[:2]
        x1, y1, x2, y2 = (int(v) for v in main.bbox)
        x1, y1, x2, y2 = max(0, x1), max(0, y1), min(w, x2), min(h, y2)
        if x2 - x1 < 10 or y2 - y1 < 10:
            return None, "Face is cut off by the frame edge"
        gray = cv2.cvtColor(img[y1:y2, x1:x2], cv2.COLOR_BGR2GRAY)
        gray = cv2.resize(gray, (112, 112), interpolation=cv2.INTER_AREA)
        blur = float(cv2.Laplacian(gray, cv2.CV_64F).var())

        emb = np.asarray(main.normed_embedding, dtype=np.float32)
        return FaceInfo(
            det_score=float(main.det_score),
            width=float(main.bbox[2] - main.bbox[0]),
            blur=blur,
            brightness=float(gray.mean()),
            yaw_ratio=yaw_ratio_from_kps(np.asarray(main.kps)),
            eye_openness=eye_openness_from_landmarks(np.asarray(main.landmark_2d_106)),
            embedding=emb,
        ), None


# ---------------------------------------------------------------------------- pure functions


def cosine(a: np.ndarray, b: np.ndarray) -> float:
    na, nb = float(np.linalg.norm(a)), float(np.linalg.norm(b))
    if na == 0.0 or nb == 0.0:
        return 0.0
    return float(np.dot(a, b) / (na * nb))


def best_similarity(stored: list[np.ndarray], live: np.ndarray) -> float:
    return max(cosine(s, live) for s in stored)


def enrollment_issue(info: FaceInfo, angle: str) -> Optional[str]:
    """Returns a user-facing reason if the capture is not good enough for enrollment."""
    if info.det_score < config.ENROLL_MIN_DET_SCORE:
        return "Face not clear enough. Improve the lighting."
    if info.width < config.ENROLL_MIN_FACE_WIDTH:
        return "Move closer to the camera."
    if info.blur < config.ENROLL_MIN_BLUR:
        return "Image is blurry. Hold still."
    lo, hi = config.ENROLL_BRIGHTNESS_RANGE
    if info.brightness < lo:
        return "Too dark. Face a light source."
    if info.brightness > hi:
        return "Too bright. Avoid strong light behind or on your face."
    if info.eye_openness < config.ENROLL_MIN_EYE_OPENNESS:
        return "Keep your eyes open."
    y = info.yaw_ratio
    smin, smax = config.SIDE_YAW_RANGE
    if angle == "FRONT":
        if abs(y) > config.FRONT_MAX_ABS_YAW:
            return "Look straight at the camera."
    elif angle == "LEFT":  # user's left => positive ratio
        if not smin <= y <= smax:
            return "Turn your head slightly to your left."
    elif angle == "RIGHT":
        if not smin <= -y <= smax:
            return "Turn your head slightly to your right."
    else:
        return "Unknown angle."
    return None


def liveness_result(neutral: FaceInfo, challenge_face: FaceInfo, challenge: str) -> tuple[bool, str]:
    """Checks that the requested action happened between the neutral and the challenge frame."""
    if cosine(neutral.embedding, challenge_face.embedding) < config.LIVENESS_SAME_PERSON_MIN:
        return False, "Challenge frame shows a different person"

    if challenge == "BLINK":  # eyes closed in the challenge frame
        if neutral.eye_openness < config.LIVENESS_NEUTRAL_MIN_EYE_OPENNESS:
            return False, "Eyes must be open in the first frame"
        if challenge_face.eye_openness <= neutral.eye_openness * config.LIVENESS_EYES_CLOSED_RATIO:
            return True, "ok"
        return False, "Eyes were not closed in the challenge frame"

    if challenge in ("TURN_LEFT", "TURN_RIGHT"):
        if abs(neutral.yaw_ratio) > config.LIVENESS_NEUTRAL_MAX_ABS_YAW:
            return False, "Face the camera in the first frame"
        delta = challenge_face.yaw_ratio - neutral.yaw_ratio
        ok = delta >= config.LIVENESS_TURN_DELTA if challenge == "TURN_LEFT" else delta <= -config.LIVENESS_TURN_DELTA
        return (True, "ok") if ok else (False, "Head turn not detected")

    return False, "Unknown challenge"
