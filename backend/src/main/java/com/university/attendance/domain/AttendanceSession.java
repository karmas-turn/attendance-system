package com.university.attendance.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "attendance_sessions")
@Getter
@Setter
@NoArgsConstructor
public class AttendanceSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_id")
    private Course course;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hall_id")
    private LectureHall hall;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by")
    private User createdBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_phase", nullable = false)
    private SessionPhase currentPhase = SessionPhase.START_WINDOW;

    @Column(name = "start_secret_seed", nullable = false)
    private String startSecretSeed;

    @Column(name = "end_secret_seed", nullable = false)
    private String endSecretSeed;

    @Column(name = "start_window_expires_at", nullable = false)
    private Instant startWindowExpiresAt;

    @Column(name = "end_window_expires_at")
    private Instant endWindowExpiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "closed_at")
    private Instant closedAt;
}
