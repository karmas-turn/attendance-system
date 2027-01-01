package com.university.attendance.domain;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "attendance_records")
@Getter
@Setter
@NoArgsConstructor
public class AttendanceRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id")
    private AttendanceSession session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id")
    private User student;

    @Column(name = "start_check_in_time")
    private Instant startCheckInTime;
    @Column(name = "start_lat")
    private Double startLat;
    @Column(name = "start_lng")
    private Double startLng;
    @Column(name = "start_distance_meters")
    private Double startDistanceMeters;
    @Column(name = "start_face_score")
    private Double startFaceScore;

    @Column(name = "end_check_in_time")
    private Instant endCheckInTime;
    @Column(name = "end_lat")
    private Double endLat;
    @Column(name = "end_lng")
    private Double endLng;
    @Column(name = "end_distance_meters")
    private Double endDistanceMeters;
    @Column(name = "end_face_score")
    private Double endFaceScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "final_status", nullable = false)
    private AttendanceStatus finalStatus = AttendanceStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "excused_by")
    private User excusedBy;

    @Column(name = "excuse_note", length = 500)
    private String excuseNote;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void touch() {
        this.updatedAt = Instant.now();
    }
}
