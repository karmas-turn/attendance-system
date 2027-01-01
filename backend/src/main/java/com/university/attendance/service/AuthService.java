package com.university.attendance.service;

import com.university.attendance.domain.AccountStatus;
import com.university.attendance.domain.Role;
import com.university.attendance.domain.User;
import com.university.attendance.repository.DepartmentRepository;
import com.university.attendance.repository.UserRepository;
import com.university.attendance.security.JwtService;
import com.university.attendance.web.ApiException;
import com.university.attendance.web.Dtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, DepartmentRepository departments, PasswordEncoder encoder,
                       JwtService jwt) {
        this.users = users;
        this.departments = departments;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    /** Self-registration for students and lecturers. The account stays PENDING until an admin approves it. */
    @Transactional
    public UserDto register(RegisterRequest req) {
        if (req.role() == Role.ADMIN) {
            throw ApiException.badRequest("Admin accounts cannot be self-registered");
        }
        String index = req.indexNumber() == null ? null : req.indexNumber().trim();
        if (req.role() == Role.STUDENT && (index == null || index.isEmpty())) {
            throw ApiException.badRequest("Index number is required for students");
        }
        if (index != null && index.isEmpty()) {
            index = null;
        }
        String email = req.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("Email is already registered");
        }
        if (index != null && users.existsByIndexNumber(index)) {
            throw ApiException.conflict("Index number is already registered");
        }
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setFullName(req.fullName().trim());
        u.setIndexNumber(index);
        u.setRole(req.role());
        u.setAccountStatus(AccountStatus.PENDING);
        if (req.departmentId() != null) {
            u.setDepartment(departments.findById(req.departmentId())
                    .orElseThrow(() -> ApiException.notFound("Department")));
        }
        return UserDto.of(users.save(u));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User u = users.findByEmailIgnoreCase(req.email().trim())
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                        "Invalid email or password"));
        switch (u.getAccountStatus()) {
            case PENDING -> throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_PENDING",
                    "Your account is awaiting administrator approval");
            case REJECTED -> throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_REJECTED",
                    "Your registration was rejected");
            case SUSPENDED -> throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED",
                    "Your account is suspended");
            default -> { }
        }
        return new AuthResponse(jwt.issue(u), jwt.ttlSeconds(), UserDto.of(u));
    }

    @Transactional(readOnly = true)
    public UserDto me(Long userId) {
        return users.findById(userId).map(UserDto::of).orElseThrow(() -> ApiException.notFound("User"));
    }
}
