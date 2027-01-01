package com.university.attendance.repository;

import com.university.attendance.domain.Enrollment;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {
    boolean existsByStudentIdAndCourseId(Long studentId, Long courseId);

    List<Enrollment> findByCourseId(Long courseId);

    List<Enrollment> findByStudentId(Long studentId);

    long countByCourseId(Long courseId);

    @Transactional
    long deleteByStudentIdAndCourseId(Long studentId, Long courseId);
}
