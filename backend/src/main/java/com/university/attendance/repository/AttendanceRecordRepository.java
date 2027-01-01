package com.university.attendance.repository;

import com.university.attendance.domain.AttendanceRecord;
import com.university.attendance.domain.AttendanceStatus;
import com.university.attendance.domain.SessionPhase;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    List<AttendanceRecord> findBySessionId(Long sessionId);

    Optional<AttendanceRecord> findBySessionIdAndStudentId(Long sessionId, Long studentId);

    long countBySessionIdAndStartCheckInTimeIsNotNull(Long sessionId);

    long countBySessionIdAndEndCheckInTimeIsNotNull(Long sessionId);

    /** Row lock used while persisting a checkpoint so that double submits cannot both succeed. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from AttendanceRecord r where r.session.id = :sessionId and r.student.id = :studentId")
    Optional<AttendanceRecord> findForUpdate(@Param("sessionId") Long sessionId, @Param("studentId") Long studentId);

    // ----- statistics (only closed sessions have final statuses) -----
    @Query("""
           select count(r) from AttendanceRecord r
           where r.student.id = :sid and r.session.course.id = :cid
             and r.session.currentPhase = :phase and r.finalStatus = :status
           """)
    long countForStudent(@Param("sid") Long studentId, @Param("cid") Long courseId,
                         @Param("phase") SessionPhase phase, @Param("status") AttendanceStatus status);

    @Query("""
           select count(r) from AttendanceRecord r
           where r.student.id = :sid and r.session.course.id = :cid
             and r.session.currentPhase = :phase and r.finalStatus <> :status
           """)
    long countForStudentExcluding(@Param("sid") Long studentId, @Param("cid") Long courseId,
                                  @Param("phase") SessionPhase phase, @Param("status") AttendanceStatus status);

    @Query("""
           select count(r) from AttendanceRecord r
           where r.session.course.id = :cid and r.session.currentPhase = :phase and r.finalStatus = :status
           """)
    long countForCourse(@Param("cid") Long courseId, @Param("phase") SessionPhase phase,
                        @Param("status") AttendanceStatus status);

    @Query("""
           select count(r) from AttendanceRecord r
           where r.session.course.id = :cid and r.session.currentPhase = :phase and r.finalStatus <> :status
           """)
    long countForCourseExcluding(@Param("cid") Long courseId, @Param("phase") SessionPhase phase,
                                 @Param("status") AttendanceStatus status);
}
