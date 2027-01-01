package com.university.attendance.security;

import com.university.attendance.domain.Role;

/** Authenticated principal placed in the SecurityContext. */
public record AuthUser(Long id, String email, Role role) {}
