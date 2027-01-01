package com.university.attendance.biometric;

import java.util.List;

public interface BiometricVerifier {
    /**
     * Compares the live frame against the stored embeddings and checks the liveness challenge.
     * Images are passed through in memory only.
     *
     * @param frame          neutral live frame (used for matching)
     * @param challengeFrame frame captured while performing the challenge
     */
    VerificationResult verify(List<float[]> storedEmbeddings, byte[] frame, byte[] challengeFrame,
                              LivenessChallenge challenge);

    /** Enrollment: validates capture quality and pose for {@code angle} and returns the 512-D embedding. */
    EmbeddingResult extract(byte[] image, FaceAngle angle);
}
