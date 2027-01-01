package com.university.attendance.web;

import com.university.attendance.domain.*;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;

/** Request and response payloads. */
public final class Dtos {
    private Dtos() {}

    // ---------- Auth ----------
    public record RegisterRequest(
            @NotBlank @Email @Size(max = 190) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(max = 150) String fullName,
            @NotNull Role role,
            @Size(max = 50) String indexNumber,
            Long departmentId) {}

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}

    public record AuthResponse(String token, long expiresInSeconds, UserDto user) {}

    public record UserDto(Long id, String email, String fullName, String indexNumber, Role role,
                          AccountStatus accountStatus, boolean faceRegistered, Long departmentId,
                          Instant createdAt) {
        public static UserDto of(User u) {
            return new UserDto(u.getId(), u.getEmail(), u.getFullName(), u.getIndexNumber(), u.getRole(),
                    u.getAccountStatus(), u.isFaceRegistered(),
                    u.getDepartment() == null ? null : u.getDepartment().getId(), u.getCreatedAt());
        }
    }

    // ---------- Departments ----------
    public record DepartmentRequest(@NotBlank @Size(max = 150) String name,
                                    @NotBlank @Size(max = 20) String code) {}

    public record DepartmentDto(Long id, String name, String code) {
        public static DepartmentDto of(Department d) {
            return new DepartmentDto(d.getId(), d.getName(), d.getCode());
        }
    }

    // ---------- Halls ----------
    public record HallRequest(
            @NotBlank @Size(max = 100) String hallName,
            @NotBlank @Size(max = 100) String buildingName,
            @DecimalMin("-90.0") @DecimalMax("90.0") double centerLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double centerLng,
            @DecimalMin(value = "10.0", message = "radius must be at least 10 m")
            @DecimalMax(value = "200.0", message = "radius must be at most 200 m") double radiusMeters) {}

    public record HallDto(Long id, String hallName, String buildingName, double centerLat, double centerLng,
                          double radiusMeters) {
        public static HallDto of(LectureHall h) {
            return new HallDto(h.getId(), h.getHallName(), h.getBuildingName(), h.getCenterLat(),
                    h.getCenterLng(), h.getRadiusMeters());
        }
    }

    // ---------- Courses ----------
    public record CourseRequest(@NotBlank @Size(max = 20) String courseCode,
                                @NotBlank @Size(max = 200) String courseTitle,
                                Long departmentId,
                                Long lecturerId) {}

    public record AssignLecturerRequest(@NotNull Long lecturerId) {}

    public record CourseDto(Long id, String courseCode, String courseTitle, Long departmentId,
                            Long lecturerId, String lecturerName, long enrolledCount) {
        public static CourseDto of(Course c, long enrolled) {
            return new CourseDto(c.getId(), c.getCourseCode(), c.getCourseTitle(),
                    c.getDepartment() == null ? null : c.getDepartment().getId(),
                    c.getLecturer() == null ? null : c.getLecturer().getId(),
                    c.getLecturer() == null ? null : c.getLecturer().getFullName(), enrolled);
        }
    }

    // ---------- Enrollments ----------
    public record EnrollRequest(@NotEmpty List<Long> studentIds) {}

    public record EnrollmentDto(Long id, Long studentId, String studentName, String indexNumber,
                                boolean faceRegistered, Instant enrolledAt) {
        public static EnrollmentDto of(Enrollment e) {
            User s = e.getStudent();
            return new EnrollmentDto(e.getId(), s.getId(), s.getFullName(), s.getIndexNumber(),
                    s.isFaceRegistered(), e.getEnrolledAt());
        }
    }

    // ---------- Biometric resets ----------
    public record ResetCreateRequest(@NotBlank @Size(max = 500) String reason) {}

    public record ResetDto(Long id, Long studentId, String studentName, String indexNumber, String reason,
                           RequestStatus status, Instant createdAt, Instant resolvedAt) {
        public static ResetDto of(BiometricResetRequest r) {
            User s = r.getStudent();
            return new ResetDto(r.getId(), s.getId(), s.getFullName(), s.getIndexNumber(), r.getReason(),
                    r.getStatus(), r.getCreatedAt(), r.getResolvedAt());
        }
    }
}
