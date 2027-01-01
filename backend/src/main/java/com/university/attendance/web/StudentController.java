package com.university.attendance.web;

import com.university.attendance.security.AuthUser;
import com.university.attendance.service.AttendanceService;
import com.university.attendance.service.StatsService;
import com.university.attendance.web.AttendanceDtos.ActiveSessionDto;
import com.university.attendance.web.AttendanceDtos.StudentCourseStats;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/student")
public class StudentController {
    private final StatsService stats;
    private final AttendanceService attendance;

    public StudentController(StatsService stats, AttendanceService attendance) {
        this.stats = stats;
        this.attendance = attendance;
    }

    /** Per-course attendance percentage with a below-75% alert flag. */
    @GetMapping("/courses")
    public List<StudentCourseStats> courses(@AuthenticationPrincipal AuthUser me) {
        return stats.forStudent(me.id());
    }

    /** Sessions of the student's courses that currently accept a check-in. */
    @GetMapping("/sessions/active")
    public List<ActiveSessionDto> active(@AuthenticationPrincipal AuthUser me) {
        return attendance.activeSessionsFor(me.id());
    }
}
