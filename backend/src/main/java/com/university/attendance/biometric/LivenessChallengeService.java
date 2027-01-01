package com.university.attendance.biometric;

import com.university.attendance.config.AppProperties;
import com.university.attendance.web.ApiException;
import com.university.attendance.web.AttendanceDtos.ChallengeDto;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Server-chosen, signed, short-lived liveness challenge. The client cannot pick an easier action
 * and cannot reuse an old challenge after {@link #VALID_SECONDS}.
 */
@Service
public class LivenessChallengeService {
    public static final int VALID_SECONDS = 60;
    private static final SecureRandom RNG = new SecureRandom();

    private final SecretKeySpec key;

    public LivenessChallengeService(AppProperties props) {
        this.key = new SecretKeySpec(("liveness-v1:" + props.jwt().secret()).getBytes(StandardCharsets.UTF_8),
                "HmacSHA256");
    }

    public ChallengeDto issue(long studentId, Instant now) {
        LivenessChallenge[] all = LivenessChallenge.values();
        LivenessChallenge c = all[RNG.nextInt(all.length)];
        long issuedAt = now.toEpochMilli();
        return new ChallengeDto(c.name(), issuedAt, sign(studentId, c.name(), issuedAt), VALID_SECONDS);
    }

    public LivenessChallenge verify(long studentId, String challenge, long issuedAtMs, String signature, Instant now) {
        if (challenge == null || signature == null) throw invalid();
        byte[] expected = Base64.getUrlDecoder().decode(sign(studentId, challenge, issuedAtMs));
        byte[] given;
        try {
            given = Base64.getUrlDecoder().decode(signature);
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
        if (!MessageDigest.isEqual(expected, given)) throw invalid();
        long ageMs = now.toEpochMilli() - issuedAtMs;
        if (ageMs < 0 || ageMs > VALID_SECONDS * 1000L) {
            throw new ApiException(HttpStatus.FORBIDDEN, "LIVENESS_CHALLENGE_EXPIRED",
                    "The liveness challenge expired. Start again.");
        }
        try {
            return LivenessChallenge.valueOf(challenge);
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
    }

    private String sign(long studentId, String challenge, long issuedAtMs) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            byte[] sig = mac.doFinal((studentId + "|" + challenge + "|" + issuedAtMs).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(sig);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.FORBIDDEN, "LIVENESS_CHALLENGE_INVALID", "Invalid liveness challenge");
    }
}
