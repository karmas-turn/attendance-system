package com.university.attendance.repository;

import com.university.attendance.domain.AttendanceSession;
import com.university.attendance.domain.SessionPhase;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttendanceSessionRepository extends JpaRepository<AttendanceSession, Long> {

    List<AttendanceSession> findByCourseLecturerIdOrderByCreatedAtDesc(Long lecturerId);

    List<AttendanceSession> findByCurrentPhaseNot(SessionPhase phase);

    boolean existsByHallIdAndCurrentPhaseNot(Long hallId, SessionPhase phase);

    boolean existsByCourseIdAndCurrentPhaseNot(Long courseId, SessionPhase phase);

    long countByCourseIdAndCurrentPhase(Long courseId, SessionPhase phase);

    @Query("""
           select s from AttendanceSession s
           where s.currentPhase in :phases
             and s.course.id in (select e.course.id from Enrollment e where e.student.id = :studentId)
           order by s.createdAt desc
           """)
    List<AttendanceSession> findOpenForStudent(@Param("studentId") Long studentId,
                                               @Param("phases") Collection<SessionPhase> phases);
}
