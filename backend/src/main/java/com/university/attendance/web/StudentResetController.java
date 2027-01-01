package com.university.attendance.web;

import com.university.attendance.security.AuthUser;
import com.university.attendance.service.AdminService;
import com.university.attendance.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Students ask an administrator to clear their registered face so they can re-enroll. */
@RestController
@RequestMapping("/api/v1/student/biometric-resets")
public class StudentResetController {
    private final AdminService service;

    public StudentResetController(AdminService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResetDto create(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody ResetCreateRequest r) {
        return service.createResetRequest(me.id(), r.reason());
    }
}
