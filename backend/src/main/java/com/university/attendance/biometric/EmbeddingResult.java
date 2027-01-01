package com.university.attendance.biometric;

/** Outcome of embedding extraction for one enrollment capture. */
public record EmbeddingResult(boolean accepted, String reason, float[] embedding) {}
