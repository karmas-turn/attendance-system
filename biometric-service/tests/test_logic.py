"""Unit tests for the pure logic (no model download needed). Run: pytest"""
import numpy as np

from app import config
from app.engine import (
    FaceInfo,
    best_similarity,
    cosine,
    enrollment_issue,
    eye_openness_from_landmarks,
    liveness_result,
    yaw_ratio_from_kps,
)


def unit(seed: int) -> np.ndarray:
    v = np.random.default_rng(seed).normal(size=512).astype(np.float32)
    return v / np.linalg.norm(v)


def face(yaw=0.0, eyes=0.3, emb=None, **kw) -> FaceInfo:
    base = dict(det_score=0.95, width=200.0, blur=120.0, brightness=130.0,
                yaw_ratio=yaw, eye_openness=eyes, embedding=emb if emb is not None else unit(1))
    base.update(kw)
    return FaceInfo(**base)


def test_cosine_identical_and_orthogonal():
    a = unit(1)
    assert abs(cosine(a, a) - 1.0) < 1e-6
    b = np.zeros(512, dtype=np.float32)
    b[0] = 1.0
    c = np.zeros(512, dtype=np.float32)
    c[1] = 1.0
    assert abs(cosine(b, c)) < 1e-9


def test_best_similarity_takes_max():
    live = unit(1)
    assert best_similarity([unit(2), unit(1), unit(3)], live) > 0.999


def test_yaw_ratio_sign():
    # left eye, right eye, nose, mouth-left, mouth-right
    frontal = np.array([[100, 100], [200, 100], [150, 140], [110, 180], [190, 180]], dtype=float)
    to_image_right = frontal.copy()
    to_image_right[2][0] = 175  # nose shifts toward image right = user's left
    assert abs(yaw_ratio_from_kps(frontal)) < 1e-6
    assert yaw_ratio_from_kps(to_image_right) > 0.2


def test_eye_openness_open_vs_closed():
    lm = np.zeros((106, 2), dtype=float)
    for lo in (33, 87):
        for i in range(10):
            lm[lo + i] = [lo + i * 3, 50 + (4 if i % 2 else 0)]  # height 4, width 27
    open_ratio = eye_openness_from_landmarks(lm)
    for lo in (33, 87):
        for i in range(10):
            lm[lo + i][1] = 50
    assert open_ratio > eye_openness_from_landmarks(lm)


def test_enrollment_angles():
    assert enrollment_issue(face(yaw=0.02), "FRONT") is None
    assert enrollment_issue(face(yaw=0.3), "FRONT") is not None
    assert enrollment_issue(face(yaw=0.2), "LEFT") is None
    assert enrollment_issue(face(yaw=-0.2), "LEFT") is not None
    assert enrollment_issue(face(yaw=-0.2), "RIGHT") is None
    assert enrollment_issue(face(width=50), "FRONT") is not None
    assert enrollment_issue(face(blur=5), "FRONT") is not None
    assert enrollment_issue(face(brightness=20), "FRONT") is not None


def test_liveness_turns():
    neutral = face(yaw=0.0)
    assert liveness_result(neutral, face(yaw=0.25), "TURN_LEFT")[0]
    assert not liveness_result(neutral, face(yaw=0.25), "TURN_RIGHT")[0]
    assert liveness_result(neutral, face(yaw=-0.25), "TURN_RIGHT")[0]
    assert not liveness_result(neutral, face(yaw=0.02), "TURN_LEFT")[0]


def test_liveness_blink_and_identity():
    neutral = face(eyes=0.32)
    assert liveness_result(neutral, face(eyes=0.08), "BLINK")[0]
    assert not liveness_result(neutral, face(eyes=0.30), "BLINK")[0]
    other = face(eyes=0.08, emb=unit(99))
    assert not liveness_result(neutral, other, "BLINK")[0]
    assert config.LIVENESS_SAME_PERSON_MIN > 0
