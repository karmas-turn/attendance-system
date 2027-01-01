package com.university.attendance.qr;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.university.attendance.domain.CheckpointType;
import com.university.attendance.web.ApiException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class QrTokenServiceTest {
    private static final int STEP = 30;
    private static final String START_SEED = "a".repeat(64);
    private static final String END_SEED = "b".repeat(64);
    /** Whole minute, so it is aligned to a 30 s step boundary. */
    private static final Instant T0 = Instant.parse("2026-03-02T10:00:00Z");

    private final QrTokenService qr = new QrTokenService(STEP);

    private String codeOf(Runnable r) {
        try {
            r.run();
            return "OK";
        } catch (ApiException e) {
            return e.getCode();
        }
    }

    @Test
    void freshTokenIsAccepted() {
        String t = qr.generate(7, CheckpointType.START, START_SEED, T0);
        assertThatCode(() -> qr.validate(t, 7, CheckpointType.START, START_SEED, T0.plusSeconds(5)))
                .doesNotThrowAnyException();
    }

    @Test
    void tokenIsStillValidInTheNextStep() {
        String t = qr.generate(7, CheckpointType.START, START_SEED, T0);
        assertThat(codeOf(() -> qr.validate(t, 7, CheckpointType.START, START_SEED, T0.plusSeconds(59)))).isEqualTo("OK");
    }

    @Test
    void tokenExpiresTwoStepsLater() {
        String t = qr.generate(7, CheckpointType.START, START_SEED, T0);
        assertThat(codeOf(() -> qr.validate(t, 7, CheckpointType.START, START_SEED, T0.plusSeconds(60)))).isEqualTo("QR_EXPIRED");
    }

    @Test
    void tokenFromTheFutureIsRejected() {
        String t = qr.generate(7, CheckpointType.START, START_SEED, T0.plusSeconds(120));
        assertThat(codeOf(() -> qr.validate(t, 7, CheckpointType.START, START_SEED, T0))).isEqualTo("QR_EXPIRED");
    }

    @Test
    void tokenRotatesEveryStep() {
        String a = qr.generate(7, CheckpointType.START, START_SEED, T0);
        String b = qr.generate(7, CheckpointType.START, START_SEED, T0.plusSeconds(STEP));
        String sameStep = qr.generate(7, CheckpointType.START, START_SEED, T0.plusSeconds(STEP - 1));
        assertThat(a).isNotEqualTo(b);
        assertThat(a).isEqualTo(sameStep);
    }

    @Test
    void wrongSeedIsRejected() {
        String t = qr.generate(7, CheckpointType.START, START_SEED, T0);
        assertThat(codeOf(() -> qr.validate(t, 7, CheckpointType.START, END_SEED, T0))).isEqualTo("INVALID_QR");
    }

    @Test
    void openingQrCannotBeUsedAsClosingQr() {
        String opening = qr.generate(7, CheckpointType.START, START_SEED, T0);
        // The server validates a closing check-in against the END seed and the END checkpoint.
        assertThat(codeOf(() -> qr.validate(opening, 7, CheckpointType.END, END_SEED, T0))).isEqualTo("INVALID_QR");
    }

    @Test
    void tokenForAnotherSessionIsRejected() {
        String t = qr.generate(7, CheckpointType.START, START_SEED, T0);
        assertThat(codeOf(() -> qr.validate(t, 8, CheckpointType.START, START_SEED, T0))).isEqualTo("INVALID_QR");
    }

    @Test
    void tamperedStepOrSignatureIsRejected() {
        String t = qr.generate(7, CheckpointType.START, START_SEED, T0);
        String[] p = t.split("\\.");
        String bumpedStep = String.join(".", p[0], p[1], p[2], String.valueOf(Long.parseLong(p[3]) + 1), p[4]);
        char last = p[4].charAt(p[4].length() - 1);
        String flipped = p[4].substring(0, p[4].length() - 1) + (last == 'A' ? 'B' : 'A');
        String badSig = String.join(".", p[0], p[1], p[2], p[3], flipped);
        assertThat(codeOf(() -> qr.validate(bumpedStep, 7, CheckpointType.START, START_SEED, T0))).isEqualTo("INVALID_QR");
        assertThat(codeOf(() -> qr.validate(badSig, 7, CheckpointType.START, START_SEED, T0))).isEqualTo("INVALID_QR");
    }

    @Test
    void malformedInputIsRejectedWithoutExceptionsLeaking() {
        for (String junk : new String[] {null, "", " ", "hello", "ATT1.1.S.1", "ATT1.x.S.1.sig", "ATT1.1.Z.1.sig",
                "ATT1.1.S.1.@@@", "X".repeat(500)}) {
            assertThat(codeOf(() -> qr.validate(junk, 1, CheckpointType.START, START_SEED, T0)))
                    .as("input: %s", junk).isEqualTo("INVALID_QR");
        }
    }

    @Test
    void rotationCountdown() {
        assertThat(qr.millisUntilRotation(T0)).isEqualTo(30_000);
        assertThat(qr.millisUntilRotation(T0.plusSeconds(10))).isEqualTo(20_000);
        assertThat(qr.millisUntilRotation(T0.plusMillis(29_999))).isEqualTo(1);
    }

    @Test
    void stepSizeIsBounded() {
        assertThatThrownBy(() -> new QrTokenService(1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new QrTokenService(600)).isInstanceOf(IllegalArgumentException.class);
    }
}
