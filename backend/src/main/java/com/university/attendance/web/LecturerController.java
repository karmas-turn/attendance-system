package com.university.attendance.web;

import com.university.attendance.security.AuthUser;
import com.university.attendance.service.AdminService;
import com.university.attendance.service.ReportService;
import com.university.attendance.service.SessionService;
import com.university.attendance.service.StatsService;
import com.university.attendance.web.AttendanceDtos.*;
import com.university.attendance.web.Dtos.HallDto;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/lecturer")
public class LecturerController {
    private final SessionService sessions;
    private final StatsService stats;
    private final ReportService reports;
    private final AdminService admin;

    public LecturerController(SessionService sessions, StatsService stats, ReportService reports, AdminService admin) {
        this.sessions = sessions;
        this.stats = stats;
        this.reports = reports;
        this.admin = admin;
    }

    @GetMapping("/courses")
    public List<LecturerCourseStats> courses(@AuthenticationPrincipal AuthUser me) {
        return stats.forLecturer(me.id());
    }

    /** Read-only hall list so lecturers can pick where the session runs. */
    @GetMapping("/halls")
    public List<HallDto> halls() {
        return admin.listHalls();
    }

    @PostMapping("/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionDto start(@AuthenticationPrincipal AuthUser me, @Valid @RequestBody StartSessionRequest r) {
        return sessions.start(me.id(), r);
    }

    @GetMapping("/sessions")
    public List<SessionDto> list(@AuthenticationPrincipal AuthUser me) {
        return sessions.list(me.id());
    }

    @GetMapping("/sessions/{id}")
    public SessionDto get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return sessions.get(me.id(), id);
    }

    @PostMapping("/sessions/{id}/lock-opening")
    public SessionDto lockOpening(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return sessions.lockOpening(me.id(), id);
    }

    @PostMapping("/sessions/{id}/open-closing")
    public SessionDto openClosing(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                  @Valid @RequestBody OpenClosingRequest r) {
        return sessions.openClosing(me.id(), id, r.durationMinutes());
    }

    @PostMapping("/sessions/{id}/close")
    public SessionDto close(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return sessions.close(me.id(), id);
    }

    @GetMapping("/sessions/{id}/qr")
    public ResponseEntity<QrDto> qr(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(sessions.currentQr(me.id(), id));
    }

    @GetMapping("/sessions/{id}/records")
    public List<RecordDto> records(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return sessions.listRecords(me.id(), id);
    }

    @PostMapping("/sessions/{id}/records/{studentId}/excuse")
    public RecordDto excuse(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                            @PathVariable Long studentId, @Valid @RequestBody ExcuseRequest r) {
        return sessions.excuse(me.id(), id, studentId, r.note());
    }

    @GetMapping("/sessions/{id}/export.csv")
    public ResponseEntity<byte[]> csv(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        ReportData data = sessions.report(me.id(), id);
        return download(reports.csv(data), "text/csv; charset=UTF-8", filename(data, "csv"));
    }

    @GetMapping("/sessions/{id}/export.pdf")
    public ResponseEntity<byte[]> pdf(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        ReportData data = sessions.report(me.id(), id);
        return download(reports.pdf(data), MediaType.APPLICATION_PDF_VALUE, filename(data, "pdf"));
    }

    private static String filename(ReportData d, String ext) {
        String code = d.session().courseCode().replaceAll("[^A-Za-z0-9_-]", "");
        return "attendance-" + code + "-session-" + d.session().id() + "." + ext;
    }

    private static ResponseEntity<byte[]> download(byte[] body, String contentType, String filename) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .body(body);
    }
}
