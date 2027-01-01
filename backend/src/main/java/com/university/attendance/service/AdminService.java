package com.university.attendance.service;

import com.university.attendance.domain.*;
import com.university.attendance.repository.*;
import com.university.attendance.web.ApiException;
import com.university.attendance.web.Dtos.*;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AdminService {
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final LectureHallRepository halls;
    private final CourseRepository courses;
    private final EnrollmentRepository enrollments;
    private final BiometricResetRequestRepository resets;
    private final JdbcTemplate jdbc;

    public AdminService(UserRepository users, DepartmentRepository departments, LectureHallRepository halls,
                        CourseRepository courses, EnrollmentRepository enrollments,
                        BiometricResetRequestRepository resets, JdbcTemplate jdbc) {
        this.users = users;
        this.departments = departments;
        this.halls = halls;
        this.courses = courses;
        this.enrollments = enrollments;
        this.resets = resets;
        this.jdbc = jdbc;
    }

    // ---------------- Departments ----------------
    @Transactional(readOnly = true)
    public List<DepartmentDto> listDepartments() {
        return departments.findAll().stream().map(DepartmentDto::of)
                .sorted(Comparator.comparing(DepartmentDto::name)).toList();
    }

    public DepartmentDto createDepartment(DepartmentRequest r) {
        if (departments.existsByCodeIgnoreCase(r.code().trim()) || departments.existsByNameIgnoreCase(r.name().trim())) {
            throw ApiException.conflict("Department name or code already exists");
        }
        Department d = new Department();
        d.setName(r.name().trim());
        d.setCode(r.code().trim().toUpperCase());
        return DepartmentDto.of(departments.save(d));
    }

    public void deleteDepartment(Long id) {
        if (!departments.existsById(id)) throw ApiException.notFound("Department");
        departments.deleteById(id);
    }

    // ---------------- Halls ----------------
    @Transactional(readOnly = true)
    public List<HallDto> listHalls() {
        return halls.findAll().stream().map(HallDto::of)
                .sorted(Comparator.comparing(HallDto::buildingName).thenComparing(HallDto::hallName)).toList();
    }

    @Transactional(readOnly = true)
    public HallDto getHall(Long id) {
        return HallDto.of(findHall(id));
    }

    public HallDto createHall(HallRequest r) {
        if (halls.existsByBuildingNameIgnoreCaseAndHallNameIgnoreCase(r.buildingName().trim(), r.hallName().trim())) {
            throw ApiException.conflict("A hall with this name already exists in that building");
        }
        LectureHall h = new LectureHall();
        apply(h, r);
        return HallDto.of(halls.save(h));
    }

    public HallDto updateHall(Long id, HallRequest r) {
        LectureHall h = findHall(id);
        apply(h, r);
        return HallDto.of(halls.save(h));
    }

    public void deleteHall(Long id) {
        findHall(id);
        halls.deleteById(id); // fails with 409 if sessions reference it
    }

    private void apply(LectureHall h, HallRequest r) {
        h.setHallName(r.hallName().trim());
        h.setBuildingName(r.buildingName().trim());
        h.setCenterLat(r.centerLat());
        h.setCenterLng(r.centerLng());
        h.setRadiusMeters(r.radiusMeters());
    }

    private LectureHall findHall(Long id) {
        return halls.findById(id).orElseThrow(() -> ApiException.notFound("Lecture hall"));
    }

    // ---------------- Courses ----------------
    @Transactional(readOnly = true)
    public List<CourseDto> listCourses() {
        return courses.findAll().stream()
                .sorted(Comparator.comparing(Course::getCourseCode))
                .map(c -> CourseDto.of(c, enrollments.countByCourseId(c.getId()))).toList();
    }

    public CourseDto createCourse(CourseRequest r) {
        String code = r.courseCode().trim().toUpperCase();
        if (courses.existsByCourseCodeIgnoreCase(code)) {
            throw ApiException.conflict("Course code already exists");
        }
        Course c = new Course();
        c.setCourseCode(code);
        c.setCourseTitle(r.courseTitle().trim());
        if (r.departmentId() != null) {
            c.setDepartment(departments.findById(r.departmentId()).orElseThrow(() -> ApiException.notFound("Department")));
        }
        if (r.lecturerId() != null) {
            c.setLecturer(requireLecturer(r.lecturerId()));
        }
        return CourseDto.of(courses.save(c), 0);
    }

    public CourseDto assignLecturer(Long courseId, Long lecturerId) {
        Course c = findCourse(courseId);
        c.setLecturer(requireLecturer(lecturerId));
        return CourseDto.of(courses.save(c), enrollments.countByCourseId(courseId));
    }

    public void deleteCourse(Long id) {
        findCourse(id);
        courses.deleteById(id);
    }

    private Course findCourse(Long id) {
        return courses.findById(id).orElseThrow(() -> ApiException.notFound("Course"));
    }

    private User requireLecturer(Long id) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("Lecturer"));
        if (u.getRole() != Role.LECTURER || u.getAccountStatus() != AccountStatus.APPROVED) {
            throw ApiException.badRequest("User " + id + " is not an approved lecturer");
        }
        return u;
    }

    // ---------------- Enrollments ----------------
    @Transactional(readOnly = true)
    public List<EnrollmentDto> listEnrollments(Long courseId) {
        findCourse(courseId);
        return enrollments.findByCourseId(courseId).stream().map(EnrollmentDto::of)
                .sorted(Comparator.comparing(EnrollmentDto::studentName)).toList();
    }

    public List<EnrollmentDto> enroll(Long courseId, List<Long> studentIds) {
        Course course = findCourse(courseId);
        for (Long sid : studentIds.stream().distinct().toList()) {
            User s = users.findById(sid).orElseThrow(() -> ApiException.notFound("Student " + sid));
            if (s.getRole() != Role.STUDENT || s.getAccountStatus() != AccountStatus.APPROVED) {
                throw ApiException.badRequest("User " + sid + " is not an approved student");
            }
            if (!enrollments.existsByStudentIdAndCourseId(sid, courseId)) {
                Enrollment e = new Enrollment();
                e.setStudent(s);
                e.setCourse(course);
                enrollments.save(e);
            }
        }
        return listEnrollments(courseId);
    }

    public void unenroll(Long courseId, Long studentId) {
        if (enrollments.deleteByStudentIdAndCourseId(studentId, courseId) == 0) {
            throw ApiException.notFound("Enrollment");
        }
    }

    // ---------------- Users ----------------
    @Transactional(readOnly = true)
    public List<UserDto> listUsers(Role role, AccountStatus status) {
        return users.findAll().stream()
                .filter(u -> role == null || u.getRole() == role)
                .filter(u -> status == null || u.getAccountStatus() == status)
                .sorted(Comparator.comparing(User::getCreatedAt).reversed())
                .map(UserDto::of).toList();
    }

    public UserDto setAccountStatus(Long userId, AccountStatus status, Long actingAdminId) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (u.getRole() == Role.ADMIN && u.getId().equals(actingAdminId)) {
            throw ApiException.badRequest("You cannot change your own account status");
        }
        u.setAccountStatus(status);
        return UserDto.of(users.save(u));
    }

    // ---------------- Biometric resets ----------------
    @Transactional(readOnly = true)
    public List<ResetDto> listResets(RequestStatus status) {
        return resets.findAll().stream()
                .filter(r -> status == null || r.getStatus() == status)
                .sorted(Comparator.comparing(BiometricResetRequest::getCreatedAt).reversed())
                .map(ResetDto::of).toList();
    }

    public ResetDto resolveReset(Long id, boolean approve, Long adminId) {
        BiometricResetRequest r = resets.findById(id).orElseThrow(() -> ApiException.notFound("Reset request"));
        if (r.getStatus() != RequestStatus.PENDING) {
            throw ApiException.conflict("Request was already resolved");
        }
        if (approve) {
            User student = r.getStudent();
            jdbc.update("DELETE FROM face_embeddings WHERE student_id = ?", student.getId());
            student.setFaceRegistered(false);
            users.save(student);
        }
        r.setStatus(approve ? RequestStatus.APPROVED : RequestStatus.REJECTED);
        r.setResolvedBy(users.getReferenceById(adminId));
        r.setResolvedAt(Instant.now());
        return ResetDto.of(resets.save(r));
    }

    // ---------------- Student-side reset request ----------------
    public ResetDto createResetRequest(Long studentId, String reason) {
        User s = users.findById(studentId).orElseThrow(() -> ApiException.notFound("User"));
        if (!s.isFaceRegistered()) {
            throw ApiException.badRequest("No registered face to reset");
        }
        if (resets.existsByStudentIdAndStatus(studentId, RequestStatus.PENDING)) {
            throw ApiException.conflict("You already have a pending reset request");
        }
        BiometricResetRequest r = new BiometricResetRequest();
        r.setStudent(s);
        r.setReason(reason.trim());
        return ResetDto.of(resets.save(r));
    }
}
