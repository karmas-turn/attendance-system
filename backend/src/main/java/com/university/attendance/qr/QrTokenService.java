package com.university.attendance.qr;

import com.university.attendance.config.AppProperties;
import com.university.attendance.domain.CheckpointType;
import com.university.attendance.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Time-rotating QR tokens.
 *
 * <pre>
 * token     = "ATT1." sessionId "." checkpoint "." step "." signature
 * checkpoint= "S" (opening) | "E" (closing)
 * step      = floor(epochSeconds / stepSeconds)
 * signature = base64url( HMAC-SHA256(seed, "ATT1|" sessionId "|" checkpoint "|" step) )
 * </pre>
 *
 * The opening and closing checkpoints use different seeds, so a photographed opening QR can never
 * satisfy the closing check-in. A token is accepted in its own step and for {@link #GRACE_STEPS}
 * following step(s) to absorb scanning and upload delay.
 */
@Service
public class QrTokenService {
    public static final int GRACE_STEPS = 1;
    private static final String PREFIX = "ATT1";
    private static final int MAX_TOKEN_LENGTH = 200;

    private final int stepSeconds;

    @Autowired
    public QrTokenService(AppProperties props) {
        this(props.qrStepSeconds());
    }

    public QrTokenService(int stepSeconds) {
        if (stepSeconds < 5 || stepSeconds > 60) {
            throw new IllegalArgumentException("QR step must be between 5 and 60 seconds");
        }
        this.stepSeconds = stepSeconds;
    }

    public int stepSeconds() {
        return stepSeconds;
    }

    public long stepOf(Instant t) {
        return Math.floorDiv(t.getEpochSecond(), (long) stepSeconds);
    }

    /** Milliseconds from {@code now} until the current step ends and the token rotates. */
    public long millisUntilRotation(Instant now) {
        long nextStepStartMs = (stepOf(now) + 1) * stepSeconds * 1000L;
        return Math.max(0, nextStepStartMs - now.toEpochMilli());
    }

    public String generate(long sessionId, CheckpointType checkpoint, String seed, Instant now) {
        return build(sessionId, checkpoint, stepOf(now), seed);
    }

    /** Throws {@link ApiException} (403 INVALID_QR / QR_EXPIRED) if the token is not acceptable. */
    public void validate(String token, long sessionId, CheckpointType expected, String seed, Instant now) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            throw invalid();
        }
        String[] parts = token.trim().split("\\.", -1);
        if (parts.length != 5 || !PREFIX.equals(parts[0]) || parts[2].length() != 1) {
            throw invalid();
        }
        long tokenSession;
        long tokenStep;
        CheckpointType tokenCheckpoint;
        try {
            tokenSession = Long.parseLong(parts[1]);
            tokenStep = Long.parseLong(parts[3]);
            tokenCheckpoint = CheckpointType.fromCode(parts[2].charAt(0));
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
        if (tokenSession != sessionId || tokenCheckpoint != expected) {
            throw invalid();
        }
        byte[] expectedSig = hmac(seed, canonical(tokenSession, tokenCheckpoint, tokenStep));
        byte[] givenSig;
        try {
            givenSig = Base64.getUrlDecoder().decode(parts[4]);
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
        if (!MessageDigest.isEqual(expectedSig, givenSig)) {
            throw invalid();
        }
        long age = stepOf(now) - tokenStep;
        if (age < 0 || age > GRACE_STEPS) {
            throw new ApiException(HttpStatus.FORBIDDEN, "QR_EXPIRED", "This QR code has expired. Scan the current one.");
        }
    }

    private String build(long sessionId, CheckpointType cp, long step, String seed) {
        String sig = Base64.getUrlEncoder().withoutPadding().encodeToString(hmac(seed, canonical(sessionId, cp, step)));
        return PREFIX + "." + sessionId + "." + cp.code() + "." + step + "." + sig;
    }

    private static String canonical(long sessionId, CheckpointType cp, long step) {
        return PREFIX + "|" + sessionId + "|" + cp.code() + "|" + step;
    }

    private static byte[] hmac(String seed, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(seed.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable", e);
        }
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.FORBIDDEN, "INVALID_QR", "Invalid QR code for this session");
    }
}
