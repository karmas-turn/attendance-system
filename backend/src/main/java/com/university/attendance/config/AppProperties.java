package com.university.attendance.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        Biometric biometric,
        double faceThreshold,
        int qrStepSeconds,
        Admin admin,
        String corsOrigins) {

    public record Jwt(String secret, long expirationMinutes) {}

    public record Biometric(String url, String apiKey) {}

    public record Admin(String email, String password) {}
}
