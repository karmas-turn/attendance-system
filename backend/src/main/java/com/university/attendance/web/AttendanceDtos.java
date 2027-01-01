package com.university.attendance.web;

import com.university.attendance.domain.*;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;

/** Payloads for sessions, check-ins and statistics. */
public final class AttendanceDtos {
    private AttendanceDtos() {}

    // ---------- Lecturer: session control ----------
    public record StartSessionRequest(@NotNull Long courseId, @NotNull Long hallId,
                                      @Min(1) @Max(120) int durationMinutes) {}

    public record OpenClosingRequest(@Min(1) @Max(60) int durationMinutes) {}

    public record ExcuseRequest(@Size(max = 500) String note) {}

    public record SessionDto(Long id, Long courseId, String courseCode, String courseTitle,
                             Long hallId, String hallName, String buildingName,
                             SessionPhase phase, Instant startWindowExpiresAt, Instant endWindowExpiresAt,
                             Instant createdAt, Instant closedAt,
                             long enrolledCount, long startCheckIns, long endCheckIns) {}

    public record QrDto(String token, CheckpointType checkpoint, long step, int stepSeconds,
                        long validForMs, Instant serverTime, Instant windowExpiresAt) {}

    public record RecordDto(Long studentId, String studentName, String indexNumber,
                            Instant startCheckInTime, Double startDistanceMeters, Double startFaceScore,
                            Instant endCheckInTime, Double endDistanceMeters, Double endFaceScore,
                            AttendanceStatus finalStatus, String excuseNote) {
        public static RecordDto of(AttendanceRecord r) {
            User s = r.getStudent();
            return new RecordDto(s.getId(), s.getFullName(), s.getIndexNumber(),
                    r.getStartCheckInTime(), r.getStartDistanceMeters(), r.getStartFaceScore(),
                    r.getEndCheckInTime(), r.getEndDistanceMeters(), r.getEndFaceScore(),
                    r.getFinalStatus(), r.getExcuseNote());
        }
    }

    public record ReportData(SessionDto session, List<RecordDto> rows) {}

    // ---------- Student: check-in ----------
    public record ChallengeDto(String challenge, long issuedAtMs, String signature, int validForSeconds) {}

    public record ConfirmResponse(CheckpointType checkpoint, AttendanceStatus finalStatus, Instant checkInTime,
                                  double distanceMeters, double faceScore) {}

    public record ActiveSessionDto(Long sessionId, String courseCode, String courseTitle, String hallName,
                                   String buildingName, CheckpointType checkpoint, Instant windowExpiresAt,
                                   boolean startCheckedIn, boolean endCheckedIn) {}

    // ---------- Statistics ----------
    public record StudentCourseStats(Long courseId, String courseCode, String courseTitle,
                                     long sessionsCounted, long present, long partial, long absent, long excused,
                                     Double percentage, boolean belowThreshold, int thresholdPercent) {}

    public record LecturerCourseStats(Long courseId, String courseCode, String courseTitle,
                                      long enrolledCount, long closedSessions, Double averageAttendancePercent) {}
}
