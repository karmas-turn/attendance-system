package com.university.attendance.repository;

import com.university.attendance.domain.BiometricResetRequest;
import com.university.attendance.domain.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BiometricResetRequestRepository extends JpaRepository<BiometricResetRequest, Long> {
    boolean existsByStudentIdAndStatus(Long studentId, RequestStatus status);
}
