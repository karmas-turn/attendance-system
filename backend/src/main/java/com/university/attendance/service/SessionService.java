package com.university.attendance.service;

import com.university.attendance.domain.*;
import com.university.attendance.qr.QrTokenService;
import com.university.attendance.repository.*;
import com.university.attendance.web.ApiException;
import com.university.attendance.web.AttendanceDtos.*;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lecturer-side session state machine: START_WINDOW -> IN_PROGRESS -> END_WINDOW -> CLOSED. */
@Service
public class SessionService {
    private static final Logger log = LoggerFactory.getLogger(SessionService.class);
    private static final SecureRandom RNG = new SecureRandom();
    /** Sessions left in END_WINDOW this long after the window expires are closed automatically. */
    private static final Duration AUTO_CLOSE_AFTER_END_WINDOW = Duration.ofMinutes(10);
    /** Hard limit for any session that was never closed. */
    private static final Duration MAX_SESSION_AGE = Duration.ofHours(12);

    private final AttendanceSessionRepository sessions;
    private final AttendanceRecordRepository records;
    private final CourseRepository courses;
    private final LectureHallRepository halls;
    private final EnrollmentRepository enrollments;
    private final UserRepository users;
    private final QrTokenService qr;
    private final Clock clock;

    public SessionService(AttendanceSessionRepository sessions, AttendanceRecordRepository records,
                          CourseRepository courses, LectureHallRepository halls, EnrollmentRepository enrollments,
                          UserRepository users, QrTokenService qr, Clock clock) {
        this.sessions = sessions;
        this.records = records;
        this.courses = courses;
        this.halls = halls;
        this.enrollments = enrollments;
        this.users = users;
        this.qr = qr;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ state transitions

    /** Creates the session in START_WINDOW and pre-creates a PENDING record for every enrolled student. */
    @Transactional
    public SessionDto start(Long lecturerId, StartSessionRequest req) {
        Course course = courses.findById(req.courseId()).orElseThrow(() -> ApiException.notFound("Course"));
        requireCourseOwner(course, lecturerId);
        LectureHall hall = halls.findById(req.hallId()).orElseThrow(() -> ApiException.notFound("Lecture hall"));
        if (sessions.existsByCourseIdAndCurrentPhaseNot(course.getId(), SessionPhase.CLOSED)) {
            throw ApiException.conflict("This course already has an open session. Close it first.");
        }
        if (sessions.existsByHallIdAndCurrentPhaseNot(hall.getId(), SessionPhase.CLOSED)) {
            throw new ApiException(HttpStatus.CONFLICT, "HALL_BUSY", "This hall already has an open session");
        }
        Instant now = clock.instant();
        AttendanceSession s = new AttendanceSession();
        s.setCourse(course);
        s.setHall(hall);
        s.setCreatedBy(users.getReferenceById(lecturerId));
        s.setCurrentPhase(SessionPhase.START_WINDOW);
        s.setStartSecretSeed(newSeed());
        s.setEndSecretSeed(newSeed());
        s.setStartWindowExpiresAt(now.plus(Duration.ofMinutes(req.durationMinutes())));
        s.setCreatedAt(now);
        s = sessions.save(s);

        for (Enrollment e : enrollments.findByCourseId(course.getId())) {
            AttendanceRecord r = new AttendanceRecord();
            r.setSession(s);
            r.setStudent(e.getStudent());
            records.save(r);
        }
        return toDto(s);
    }

    /** START_WINDOW -> IN_PROGRESS (manual lock; also done automatically when the window expires). */
    @Transactional
    public SessionDto lockOpening(Long lecturerId, Long sessionId) {
        AttendanceSession s = owned(lecturerId, sessionId);
        requirePhase(s, SessionPhase.START_WINDOW);
        s.setCurrentPhase(SessionPhase.IN_PROGRESS);
        Instant now = clock.instant();
        if (s.getStartWindowExpiresAt().isAfter(now)) {
            s.setStartWindowExpiresAt(now);
        }
        return toDto(sessions.save(s));
    }

    /** IN_PROGRESS -> END_WINDOW, with a fresh closing QR backed by the separate end seed. */
    @Transactional
    public SessionDto openClosing(Long lecturerId, Long sessionId, int durationMinutes) {
        AttendanceSession s = owned(lecturerId, sessionId);
        if (s.getCurrentPhase() == SessionPhase.START_WINDOW) {
            throw invalidTransition("Lock the opening window before opening the closing check-in");
        }
        requirePhase(s, SessionPhase.IN_PROGRESS);
        s.setCurrentPhase(SessionPhase.END_WINDOW);
        s.setEndWindowExpiresAt(clock.instant().plus(Duration.ofMinutes(durationMinutes)));
        return toDto(sessions.save(s));
    }

    /** Any open phase -> CLOSED, computing the final status of every record. */
    @Transactional
    public SessionDto close(Long lecturerId, Long sessionId) {
        AttendanceSession s = owned(lecturerId, sessionId);
        if (s.getCurrentPhase() != SessionPhase.CLOSED) {
            closeInternal(s);
        }
        return toDto(s);
    }

    private void closeInternal(AttendanceSession s) {
        Instant now = clock.instant();
        for (AttendanceRecord r : records.findBySessionId(s.getId())) {
            if (r.getFinalStatus() == AttendanceStatus.EXCUSED) continue;
            boolean start = r.getStartCheckInTime() != null;
            boolean end = r.getEndCheckInTime() != null;
            if (start && end) {
                r.setFinalStatus(AttendanceStatus.PRESENT);
            } else if (start) {
                r.setFinalStatus(AttendanceStatus.PARTIAL_START_ONLY);
            } else {
                r.setFinalStatus(AttendanceStatus.ABSENT);
            }
        }
        s.setCurrentPhase(SessionPhase.CLOSED);
        s.setClosedAt(now);
        sessions.save(s);
    }

    /** Persists time-based transitions so that the lecturer UI and the database agree. */
    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void housekeeping() {
        Instant now = clock.instant();
        for (AttendanceSession s : sessions.findByCurrentPhaseNot(SessionPhase.CLOSED)) {
            try {
                if (s.getCreatedAt().plus(MAX_SESSION_AGE).isBefore(now)) {
                    closeInternal(s);
                } else if (s.getCurrentPhase() == SessionPhase.START_WINDOW
                        && now.isAfter(s.getStartWindowExpiresAt())) {
                    s.setCurrentPhase(SessionPhase.IN_PROGRESS);
                    sessions.save(s);
                } else if (s.getCurrentPhase() == SessionPhase.END_WINDOW && s.getEndWindowExpiresAt() != null
                        && now.isAfter(s.getEndWindowExpiresAt().plus(AUTO_CLOSE_AFTER_END_WINDOW))) {
                    closeInternal(s);
                }
            } catch (RuntimeException e) {
                log.error("Housekeeping failed for session {}", s.getId(), e);
            }
        }
    }

    // ------------------------------------------------------------------ QR

    @Transactional(readOnly = true)
    public QrDto currentQr(Long lecturerId, Long sessionId) {
        AttendanceSession s = owned(lecturerId, sessionId);
        Instant now = clock.instant();
        CheckpointType cp;
        String seed;
        Instant expires;
        if (s.getCurrentPhase() == SessionPhase.START_WINDOW && !now.isAfter(s.getStartWindowExpiresAt())) {
            cp = CheckpointType.START;
            seed = s.getStartSecretSeed();
            expires = s.getStartWindowExpiresAt();
        } else if (s.getCurrentPhase() == SessionPhase.END_WINDOW && s.getEndWindowExpiresAt() != null
                && !now.isAfter(s.getEndWindowExpiresAt())) {
            cp = CheckpointType.END;
            seed = s.getEndSecretSeed();
            expires = s.getEndWindowExpiresAt();
        } else {
            throw new ApiException(HttpStatus.CONFLICT, "NO_ACTIVE_QR", "No check-in window is open for this session");
        }
        return new QrDto(qr.generate(s.getId(), cp, seed, now), cp, qr.stepOf(now), qr.stepSeconds(),
                qr.millisUntilRotation(now), now, expires);
    }

    // ------------------------------------------------------------------ queries

    @Transactional(readOnly = true)
    public List<SessionDto> list(Long lecturerId) {
        return sessions.findByCourseLecturerIdOrderByCreatedAtDesc(lecturerId).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public SessionDto get(Long lecturerId, Long sessionId) {
        return toDto(owned(lecturerId, sessionId));
    }

    @Transactional(readOnly = true)
    public List<RecordDto> listRecords(Long lecturerId, Long sessionId) {
        owned(lecturerId, sessionId);
        return records.findBySessionId(sessionId).stream().map(RecordDto::of)
                .sorted(Comparator.comparing(RecordDto::studentName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    @Transactional(readOnly = true)
    public ReportData report(Long lecturerId, Long sessionId) {
        AttendanceSession s = owned(lecturerId, sessionId);
        return new ReportData(toDto(s), listRecords(lecturerId, sessionId));
    }

    @Transactional
    public RecordDto excuse(Long lecturerId, Long sessionId, Long studentId, String note) {
        AttendanceSession s = owned(lecturerId, sessionId);
        AttendanceRecord r = records.findBySessionIdAndStudentId(sessionId, studentId)
                .orElseGet(() -> {
                    if (!enrollments.existsByStudentIdAndCourseId(studentId, s.getCourse().getId())) {
                        throw ApiException.notFound("Enrolled student");
                    }
                    AttendanceRecord created = new AttendanceRecord();
                    created.setSession(s);
                    created.setStudent(users.getReferenceById(studentId));
                    return created;
                });
        r.setFinalStatus(AttendanceStatus.EXCUSED);
        r.setExcusedBy(users.getReferenceById(lecturerId));
        r.setExcuseNote(note == null || note.isBlank() ? null : note.trim());
        return RecordDto.of(records.save(r));
    }

    // ------------------------------------------------------------------ helpers

    private AttendanceSession owned(Long lecturerId, Long sessionId) {
        AttendanceSession s = sessions.findById(sessionId).orElseThrow(() -> ApiException.notFound("Session"));
        requireCourseOwner(s.getCourse(), lecturerId);
        return s;
    }

    private static void requireCourseOwner(Course course, Long lecturerId) {
        if (course.getLecturer() == null || !course.getLecturer().getId().equals(lecturerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "NOT_COURSE_LECTURER", "You are not the lecturer of this course");
        }
    }

    private static void requirePhase(AttendanceSession s, SessionPhase expected) {
        if (s.getCurrentPhase() != expected) {
            throw invalidTransition("Session is " + s.getCurrentPhase() + ", expected " + expected);
        }
    }

    private static ApiException invalidTransition(String message) {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_TRANSITION", message);
    }

    private static String newSeed() {
        byte[] b = new byte[32];
        RNG.nextBytes(b);
        return HexFormat.of().formatHex(b);
    }

    SessionDto toDto(AttendanceSession s) {
        Course c = s.getCourse();
        LectureHall h = s.getHall();
        return new SessionDto(s.getId(), c.getId(), c.getCourseCode(), c.getCourseTitle(), h.getId(),
                h.getHallName(), h.getBuildingName(), s.getCurrentPhase(), s.getStartWindowExpiresAt(),
                s.getEndWindowExpiresAt(), s.getCreatedAt(), s.getClosedAt(),
                enrollments.countByCourseId(c.getId()),
                records.countBySessionIdAndStartCheckInTimeIsNotNull(s.getId()),
                records.countBySessionIdAndEndCheckInTimeIsNotNull(s.getId()));
    }
}
