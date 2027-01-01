package com.university.attendance.web;

import com.university.attendance.biometric.LivenessChallengeService;
import com.university.attendance.security.AuthUser;
import com.university.attendance.service.AttendanceService;
import com.university.attendance.service.AttendanceService.ConfirmCommand;
import com.university.attendance.web.AttendanceDtos.ChallengeDto;
import com.university.attendance.web.AttendanceDtos.ConfirmResponse;
import java.io.IOException;
import java.time.Clock;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/attendance")
public class AttendanceController {
    private final AttendanceService attendance;
    private final LivenessChallengeService liveness;
    private final Clock clock;

    public AttendanceController(AttendanceService attendance, LivenessChallengeService liveness, Clock clock) {
        this.attendance = attendance;
        this.liveness = liveness;
        this.clock = clock;
    }

    /** Issues a signed, random liveness action (blink / turn left / turn right), valid for 60 seconds. */
    @GetMapping("/liveness-challenge")
    public ChallengeDto challenge(@AuthenticationPrincipal AuthUser me) {
        return liveness.issue(me.id(), clock.instant());
    }

    @PostMapping(value = "/confirm", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ConfirmResponse confirm(
            @AuthenticationPrincipal AuthUser me,
            @RequestParam Long sessionId,
            @RequestParam String qrToken,
            @RequestParam double latitude,
            @RequestParam double longitude,
            @RequestParam double accuracyMeters,
            @RequestParam long gpsTimestampMs,
            @RequestParam String challenge,
            @RequestParam long challengeIssuedAtMs,
            @RequestParam String challengeSignature,
            @RequestParam("frame") MultipartFile frame,
            @RequestParam("challengeFrame") MultipartFile challengeFrame) throws IOException {
        byte[] f = ImageUploads.read(frame, "frame");
        byte[] cf = ImageUploads.read(challengeFrame, "challengeFrame");
        return attendance.confirm(me.id(), new ConfirmCommand(sessionId, qrToken, latitude, longitude,
                accuracyMeters, gpsTimestampMs, challenge, challengeIssuedAtMs, challengeSignature, f, cf));
    }

}
