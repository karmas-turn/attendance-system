package com.university.attendance.service;

import com.university.attendance.domain.AttendanceStatus;
import com.university.attendance.domain.Course;
import com.university.attendance.domain.Enrollment;
import com.university.attendance.domain.SessionPhase;
import com.university.attendance.repository.AttendanceRecordRepository;
import com.university.attendance.repository.AttendanceSessionRepository;
import com.university.attendance.repository.CourseRepository;
import com.university.attendance.repository.EnrollmentRepository;
import com.university.attendance.web.AttendanceDtos.LecturerCourseStats;
import com.university.attendance.web.AttendanceDtos.StudentCourseStats;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Percentages use closed sessions only. EXCUSED records are removed from the denominator;
 * PARTIAL_START_ONLY and ABSENT count against the student.
 */
@Service
@Transactional(readOnly = true)
public class StatsService {
    public static final int ALERT_THRESHOLD_PERCENT = 75;
    private static final SessionPhase CLOSED = SessionPhase.CLOSED;

    private final AttendanceRecordRepository records;
    private final AttendanceSessionRepository sessions;
    private final EnrollmentRepository enrollments;
    private final CourseRepository courses;

    public StatsService(AttendanceRecordRepository records, AttendanceSessionRepository sessions,
                        EnrollmentRepository enrollments, CourseRepository courses) {
        this.records = records;
        this.sessions = sessions;
        this.enrollments = enrollments;
        this.courses = courses;
    }

    public List<StudentCourseStats> forStudent(Long studentId) {
        return enrollments.findByStudentId(studentId).stream()
                .map(Enrollment::getCourse)
                .sorted(Comparator.comparing(Course::getCourseCode))
                .map(c -> {
                    long present = records.countForStudent(studentId, c.getId(), CLOSED, AttendanceStatus.PRESENT);
                    long partial = records.countForStudent(studentId, c.getId(), CLOSED, AttendanceStatus.PARTIAL_START_ONLY);
                    long absent = records.countForStudent(studentId, c.getId(), CLOSED, AttendanceStatus.ABSENT);
                    long excused = records.countForStudent(studentId, c.getId(), CLOSED, AttendanceStatus.EXCUSED);
                    long counted = records.countForStudentExcluding(studentId, c.getId(), CLOSED, AttendanceStatus.EXCUSED);
                    Double pct = percent(present, counted);
                    boolean below = pct != null && pct < ALERT_THRESHOLD_PERCENT;
                    return new StudentCourseStats(c.getId(), c.getCourseCode(), c.getCourseTitle(), counted,
                            present, partial, absent, excused, pct, below, ALERT_THRESHOLD_PERCENT);
                }).toList();
    }

    public List<LecturerCourseStats> forLecturer(Long lecturerId) {
        return courses.findByLecturerId(lecturerId).stream()
                .sorted(Comparator.comparing(Course::getCourseCode))
                .map(c -> {
                    long present = records.countForCourse(c.getId(), CLOSED, AttendanceStatus.PRESENT);
                    long counted = records.countForCourseExcluding(c.getId(), CLOSED, AttendanceStatus.EXCUSED);
                    return new LecturerCourseStats(c.getId(), c.getCourseCode(), c.getCourseTitle(),
                            enrollments.countByCourseId(c.getId()),
                            sessions.countByCourseIdAndCurrentPhase(c.getId(), CLOSED),
                            percent(present, counted));
                }).toList();
    }

    private static Double percent(long present, long counted) {
        if (counted == 0) return null;
        return Math.round(present * 1000.0 / counted) / 10.0;
    }
}
