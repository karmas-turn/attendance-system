package com.university.attendance.service;

import com.university.attendance.biometric.BiometricVerifier;
import com.university.attendance.biometric.FaceEmbeddingStore;
import com.university.attendance.biometric.LivenessChallenge;
import com.university.attendance.biometric.LivenessChallengeService;
import com.university.attendance.biometric.VerificationResult;
import com.university.attendance.config.AppProperties;
import com.university.attendance.domain.*;
import com.university.attendance.geo.GeoUtils;
import com.university.attendance.qr.QrTokenService;
import com.university.attendance.repository.*;
import com.university.attendance.web.ApiException;
import com.university.attendance.web.AttendanceDtos.*;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Dual-checkpoint verification pipeline. Checks run cheapest-first and stop at the first failure:
 * 1 auth/enrollment, 2 phase and sequence, 3 QR, 4 geofence and GPS telemetry, 5 biometrics, 6 persist.
 * The biometric call (slow, remote) runs outside any database transaction.
 */
@Service
public class AttendanceService {
    public static final double MAX_GPS_ACCURACY_METERS = 50.0;
    public static final long MAX_GPS_AGE_MS = 10_000;

    /** Raw request data. Frames are held in memory only and never persisted. */
    public record ConfirmCommand(Long sessionId, String qrToken, double latitude, double longitude,
                                 double accuracyMeters, long gpsTimestampMs,
                                 String challenge, long challengeIssuedAtMs, String challengeSignature,
                                 byte[] frame, byte[] challengeFrame) {}

    private record Context(Long sessionId, CheckpointType checkpoint, double distanceMeters) {}

    private final AttendanceSessionRepository sessions;
    private final AttendanceRecordRepository records;
    private final EnrollmentRepository enrollments;
    private final UserRepository users;
    private final QrTokenService qr;
    private final LivenessChallengeService liveness;
    private final FaceEmbeddingStore embeddings;
    private final BiometricVerifier verifier;
    private final AppProperties props;
    private final Clock clock;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public AttendanceService(AttendanceSessionRepository sessions, AttendanceRecordRepository records,
                             EnrollmentRepository enrollments, UserRepository users, QrTokenService qr,
                             LivenessChallengeService liveness, FaceEmbeddingStore embeddings,
                             BiometricVerifier verifier, AppProperties props, Clock clock,
                             PlatformTransactionManager tm) {
        this.sessions = sessions;
        this.records = records;
        this.enrollments = enrollments;
        this.users = users;
        this.qr = qr;
        this.liveness = liveness;
        this.embeddings = embeddings;
        this.verifier = verifier;
        this.props = props;
        this.clock = clock;
        this.readTx = new TransactionTemplate(tm);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(tm);
    }

    public ConfirmResponse confirm(Long studentId, ConfirmCommand cmd) {
        // Steps 1 to 4: cheap checks, read-only transaction.
        Context ctx = readTx.execute(status -> validateCheap(studentId, cmd));

        // Step 5: biometrics, outside of any transaction.
        double score = verifyFace(studentId, cmd);

        // Step 6: persist.
        return writeTx.execute(status -> persist(studentId, cmd, ctx, score));
    }

    // --------------------------------------------------------------- steps 1 to 4

    private Context validateCheap(Long studentId, ConfirmCommand cmd) {
        Instant now = clock.instant();

        // 1. Auth and enrollment (the STUDENT role itself is enforced by Spring Security).
        AttendanceSession s = sessions.findById(cmd.sessionId()).orElseThrow(() -> ApiException.notFound("Session"));
        if (!enrollments.existsByStudentIdAndCourseId(studentId, s.getCourse().getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_ENROLLED", "You are not enrolled in this course");
        }
        User student = users.findById(studentId).orElseThrow(() -> ApiException.notFound("User"));
        if (!student.isFaceRegistered()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FACE_NOT_REGISTERED",
                    "Complete face registration before checking in");
        }

        // 2. Phase and sequence integrity.
        CheckpointType cp = activeCheckpoint(s, now);
        AttendanceRecord existing = records.findBySessionIdAndStudentId(s.getId(), studentId).orElse(null);
        assertSequence(cp, existing);

        // 3. Dynamic QR (HMAC-SHA256, rotating).
        String seed = cp == CheckpointType.START ? s.getStartSecretSeed() : s.getEndSecretSeed();
        qr.validate(cmd.qrToken(), s.getId(), cp, seed, now);

        // 4. GPS telemetry then geofence.
        if (!GeoUtils.isValidCoordinate(cmd.latitude(), cmd.longitude())) {
            throw ApiException.badRequest("Invalid GPS coordinates");
        }
        if (!Double.isFinite(cmd.accuracyMeters()) || cmd.accuracyMeters() < 0
                || cmd.accuracyMeters() > MAX_GPS_ACCURACY_METERS) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "GPS_ACCURACY_TOO_LOW",
                    "GPS accuracy must be within " + (int) MAX_GPS_ACCURACY_METERS + " m. Move to an open area and retry.");
        }
        long lagMs = Duration.between(Instant.ofEpochMilli(cmd.gpsTimestampMs()), now).toMillis();
        if (lagMs > MAX_GPS_AGE_MS || lagMs < -MAX_GPS_AGE_MS) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "GPS_TIMESTAMP_STALE",
                    "GPS reading is stale. Wait for a fresh fix and retry.");
        }
        LectureHall hall = s.getHall();
        double distance = GeoUtils.haversineMeters(cmd.latitude(), cmd.longitude(),
                hall.getCenterLat(), hall.getCenterLng());
        if (distance > hall.getRadiusMeters()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "OUT_OF_GEOFENCE",
                    String.format("You are %.0f m from the hall centre; the allowed radius is %.0f m.",
                            distance, hall.getRadiusMeters()));
        }
        return new Context(s.getId(), cp, distance);
    }

    /** Which checkpoint is accepting check-ins right now, or 409 if none. */
    private static CheckpointType activeCheckpoint(AttendanceSession s, Instant now) {
        if (s.getCurrentPhase() == SessionPhase.START_WINDOW && !now.isAfter(s.getStartWindowExpiresAt())) {
            return CheckpointType.START;
        }
        if (s.getCurrentPhase() == SessionPhase.END_WINDOW && s.getEndWindowExpiresAt() != null
                && !now.isAfter(s.getEndWindowExpiresAt())) {
            return CheckpointType.END;
        }
        throw new ApiException(HttpStatus.CONFLICT, "CHECKIN_NOT_OPEN",
                "Check-in is not open for this session (phase: " + s.getCurrentPhase() + ")");
    }

    private static void assertSequence(CheckpointType cp, AttendanceRecord rec) {
        if (cp == CheckpointType.START) {
            if (rec != null && rec.getStartCheckInTime() != null) {
                throw new ApiException(HttpStatus.CONFLICT, "ALREADY_CHECKED_IN", "Opening check-in already recorded");
            }
        } else {
            if (rec == null || rec.getStartCheckInTime() == null) {
                throw new ApiException(HttpStatus.FORBIDDEN, "START_CHECKIN_MISSING",
                        "You did not complete the opening check-in, so closing check-in is not allowed");
            }
            if (rec.getEndCheckInTime() != null) {
                throw new ApiException(HttpStatus.CONFLICT, "ALREADY_CHECKED_IN", "Closing check-in already recorded");
            }
        }
    }

    // --------------------------------------------------------------- step 5

    private double verifyFace(Long studentId, ConfirmCommand cmd) {
        Instant now = clock.instant();
        LivenessChallenge challenge = liveness.verify(studentId, cmd.challenge(), cmd.challengeIssuedAtMs(),
                cmd.challengeSignature(), now);
        List<float[]> stored = embeddings.load(studentId);
        if (stored.isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FACE_NOT_REGISTERED", "No registered face found");
        }
        VerificationResult r = verifier.verify(stored, cmd.frame(), cmd.challengeFrame(), challenge);
        if (!r.faceDetected()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "NO_FACE_DETECTED",
                    "No single clear face was detected. Face the camera in good light.");
        }
        if (!r.livenessPassed()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "LIVENESS_FAILED", "Liveness check failed. Try again.");
        }
        if (r.score() < props.faceThreshold()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FACE_MISMATCH", "Face does not match your registered face");
        }
        return r.score();
    }

    // --------------------------------------------------------------- step 6

    private ConfirmResponse persist(Long studentId, ConfirmCommand cmd, Context ctx, double score) {
        Instant now = clock.instant();
        AttendanceSession s = sessions.findById(ctx.sessionId()).orElseThrow(() -> ApiException.notFound("Session"));
        // The window may have closed while the biometric call was running.
        if (activeCheckpoint(s, now) != ctx.checkpoint()) {
            throw new ApiException(HttpStatus.CONFLICT, "CHECKIN_NOT_OPEN", "Check-in window changed. Please retry.");
        }
        AttendanceRecord rec = records.findForUpdate(s.getId(), studentId).orElseGet(() -> {
            AttendanceRecord created = new AttendanceRecord();
            created.setSession(s);
            created.setStudent(users.getReferenceById(studentId));
            return created;
        });
        assertSequence(ctx.checkpoint(), rec.getId() == null ? null : rec);

        boolean excused = rec.getFinalStatus() == AttendanceStatus.EXCUSED;
        if (ctx.checkpoint() == CheckpointType.START) {
            rec.setStartCheckInTime(now);
            rec.setStartLat(cmd.latitude());
            rec.setStartLng(cmd.longitude());
            rec.setStartDistanceMeters(ctx.distanceMeters());
            rec.setStartFaceScore(score);
            if (!excused) rec.setFinalStatus(AttendanceStatus.CHECKED_IN_START);
        } else {
            rec.setEndCheckInTime(now);
            rec.setEndLat(cmd.latitude());
            rec.setEndLng(cmd.longitude());
            rec.setEndDistanceMeters(ctx.distanceMeters());
            rec.setEndFaceScore(score);
            if (!excused) rec.setFinalStatus(AttendanceStatus.PRESENT);
        }
        records.save(rec);
        return new ConfirmResponse(ctx.checkpoint(), rec.getFinalStatus(), now, ctx.distanceMeters(), score);
    }

    // --------------------------------------------------------------- student session list

    public List<ActiveSessionDto> activeSessionsFor(Long studentId) {
        return readTx.execute(status -> {
            Instant now = clock.instant();
            return sessions.findOpenForStudent(studentId, Set.of(SessionPhase.START_WINDOW, SessionPhase.END_WINDOW))
                    .stream()
                    .map(s -> {
                        CheckpointType cp;
                        Instant expires;
                        if (s.getCurrentPhase() == SessionPhase.START_WINDOW) {
                            cp = CheckpointType.START;
                            expires = s.getStartWindowExpiresAt();
                        } else {
                            cp = CheckpointType.END;
                            expires = s.getEndWindowExpiresAt();
                        }
                        if (expires == null || now.isAfter(expires)) return null;
                        AttendanceRecord r = records.findBySessionIdAndStudentId(s.getId(), studentId).orElse(null);
                        return new ActiveSessionDto(s.getId(), s.getCourse().getCourseCode(),
                                s.getCourse().getCourseTitle(), s.getHall().getHallName(),
                                s.getHall().getBuildingName(), cp, expires,
                                r != null && r.getStartCheckInTime() != null,
                                r != null && r.getEndCheckInTime() != null);
                    })
                    .filter(java.util.Objects::nonNull)
                    .toList();
        });
    }
}
