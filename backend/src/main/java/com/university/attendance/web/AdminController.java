package com.university.attendance.web;

import com.university.attendance.domain.AccountStatus;
import com.university.attendance.domain.RequestStatus;
import com.university.attendance.domain.Role;
import com.university.attendance.security.AuthUser;
import com.university.attendance.service.AdminService;
import com.university.attendance.web.Dtos.*;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    private final AdminService admin;

    public AdminController(AdminService admin) {
        this.admin = admin;
    }

    // ----- Departments -----
    @GetMapping("/departments")
    public List<DepartmentDto> departments() { return admin.listDepartments(); }

    @PostMapping("/departments")
    @ResponseStatus(HttpStatus.CREATED)
    public DepartmentDto createDepartment(@Valid @RequestBody DepartmentRequest r) { return admin.createDepartment(r); }

    @DeleteMapping("/departments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteDepartment(@PathVariable Long id) { admin.deleteDepartment(id); }

    // ----- Halls -----
    @GetMapping("/halls")
    public List<HallDto> halls() { return admin.listHalls(); }

    @GetMapping("/halls/{id}")
    public HallDto hall(@PathVariable Long id) { return admin.getHall(id); }

    @PostMapping("/halls")
    @ResponseStatus(HttpStatus.CREATED)
    public HallDto createHall(@Valid @RequestBody HallRequest r) { return admin.createHall(r); }

    @PutMapping("/halls/{id}")
    public HallDto updateHall(@PathVariable Long id, @Valid @RequestBody HallRequest r) { return admin.updateHall(id, r); }

    @DeleteMapping("/halls/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteHall(@PathVariable Long id) { admin.deleteHall(id); }

    // ----- Courses -----
    @GetMapping("/courses")
    public List<CourseDto> courses() { return admin.listCourses(); }

    @PostMapping("/courses")
    @ResponseStatus(HttpStatus.CREATED)
    public CourseDto createCourse(@Valid @RequestBody CourseRequest r) { return admin.createCourse(r); }

    @PutMapping("/courses/{id}/lecturer")
    public CourseDto assignLecturer(@PathVariable Long id, @Valid @RequestBody AssignLecturerRequest r) {
        return admin.assignLecturer(id, r.lecturerId());
    }

    @DeleteMapping("/courses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCourse(@PathVariable Long id) { admin.deleteCourse(id); }

    // ----- Enrollments -----
    @GetMapping("/courses/{id}/enrollments")
    public List<EnrollmentDto> enrollments(@PathVariable Long id) { return admin.listEnrollments(id); }

    @PostMapping("/courses/{id}/enrollments")
    @ResponseStatus(HttpStatus.CREATED)
    public List<EnrollmentDto> enroll(@PathVariable Long id, @Valid @RequestBody EnrollRequest r) {
        return admin.enroll(id, r.studentIds());
    }

    @DeleteMapping("/courses/{id}/enrollments/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unenroll(@PathVariable Long id, @PathVariable Long studentId) { admin.unenroll(id, studentId); }

    // ----- Users -----
    @GetMapping("/users")
    public List<UserDto> users(@RequestParam(required = false) Role role,
                               @RequestParam(required = false) AccountStatus status) {
        return admin.listUsers(role, status);
    }

    @PostMapping("/users/{id}/approve")
    public UserDto approve(@PathVariable Long id, @AuthenticationPrincipal AuthUser me) {
        return admin.setAccountStatus(id, AccountStatus.APPROVED, me.id());
    }

    @PostMapping("/users/{id}/reject")
    public UserDto reject(@PathVariable Long id, @AuthenticationPrincipal AuthUser me) {
        return admin.setAccountStatus(id, AccountStatus.REJECTED, me.id());
    }

    @PostMapping("/users/{id}/suspend")
    public UserDto suspend(@PathVariable Long id, @AuthenticationPrincipal AuthUser me) {
        return admin.setAccountStatus(id, AccountStatus.SUSPENDED, me.id());
    }

    // ----- Biometric resets -----
    @GetMapping("/biometric-resets")
    public List<ResetDto> resets(@RequestParam(required = false) RequestStatus status) {
        return admin.listResets(status);
    }

    @PostMapping("/biometric-resets/{id}/approve")
    public ResetDto approveReset(@PathVariable Long id, @AuthenticationPrincipal AuthUser me) {
        return admin.resolveReset(id, true, me.id());
    }

    @PostMapping("/biometric-resets/{id}/reject")
    public ResetDto rejectReset(@PathVariable Long id, @AuthenticationPrincipal AuthUser me) {
        return admin.resolveReset(id, false, me.id());
    }
}
