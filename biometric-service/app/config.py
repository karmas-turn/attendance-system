"""Runtime configuration and tunable thresholds.

All image-quality and liveness thresholds are heuristics. Calibrate them with real webcam
captures from your own users (see the testing guide) before relying on them.
"""
import os

API_KEY: str = os.environ.get("INTERNAL_API_KEY", "")
# Informational only: the accept/reject decision at the 0.85 threshold is made by the Spring backend.
MATCH_THRESHOLD: float = float(os.environ.get("MATCH_THRESHOLD", "0.85"))

MODEL_NAME: str = os.environ.get("INSIGHTFACE_MODEL", "buffalo_l")
EMBEDDING_DIM: int = 512

# Input limits
MAX_IMAGE_BYTES: int = 2 * 1024 * 1024
MAX_IMAGE_SIDE_PX: int = 4096  # reject larger images before decoding (decompression-bomb guard)
MAX_DIM: int = 1280            # larger images are downscaled for speed
MIN_IMAGE_SIDE_PX: int = 120

# Face selection
MIN_DET_SCORE: float = 0.6
MULTI_FACE_RATIO: float = 0.35   # a second face this large (by area) relative to the main one is rejected

# Enrollment quality
ENROLL_MIN_DET_SCORE: float = 0.7
ENROLL_MIN_FACE_WIDTH: float = 100.0
ENROLL_MIN_BLUR: float = 30.0          # variance of Laplacian on a 112x112 crop
ENROLL_BRIGHTNESS_RANGE = (60.0, 200.0)
ENROLL_MIN_EYE_OPENNESS: float = 0.18
FRONT_MAX_ABS_YAW: float = 0.10
SIDE_YAW_RANGE = (0.10, 0.55)          # |yaw ratio| required for "slight left/right"

# Liveness
LIVENESS_NEUTRAL_MAX_ABS_YAW: float = 0.12
LIVENESS_TURN_DELTA: float = 0.12
LIVENESS_NEUTRAL_MIN_EYE_OPENNESS: float = 0.20
LIVENESS_EYES_CLOSED_RATIO: float = 0.65   # challenge-frame openness must drop below this share of neutral
LIVENESS_SAME_PERSON_MIN: float = 0.60     # challenge frame must show the same person as the neutral frame
