package com.university.attendance.biometric;

/**
 * @param faceDetected   a single usable face was found in the live frame
 * @param livenessPassed the requested challenge action was observed between the two frames
 * @param score          best cosine similarity against the stored embeddings (0 when no face)
 * @param reason         optional human-readable detail from the biometric service
 */
public record VerificationResult(boolean faceDetected, boolean livenessPassed, double score, String reason) {}
