package com.university.attendance.web;

import com.university.attendance.biometric.FaceAngle;
import com.university.attendance.security.AuthUser;
import com.university.attendance.service.FaceEnrollmentService;
import java.io.IOException;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/student/face")
public class FaceController {
    public record FaceStatus(boolean registered) {}

    private final FaceEnrollmentService enrollment;

    public FaceController(FaceEnrollmentService enrollment) {
        this.enrollment = enrollment;
    }

    @GetMapping("/status")
    public FaceStatus status(@AuthenticationPrincipal AuthUser me) {
        return new FaceStatus(enrollment.isRegistered(me.id()));
    }

    /** Multi-angle onboarding. Un-mirrored frames: "left" means the student's own left. */
    @PostMapping(value = "/register", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FaceStatus register(@AuthenticationPrincipal AuthUser me,
                               @RequestParam("front") MultipartFile front,
                               @RequestParam("left") MultipartFile left,
                               @RequestParam("right") MultipartFile right) throws IOException {
        Map<FaceAngle, byte[]> images = new EnumMap<>(FaceAngle.class);
        images.put(FaceAngle.FRONT, ImageUploads.read(front, "front"));
        images.put(FaceAngle.LEFT, ImageUploads.read(left, "left"));
        images.put(FaceAngle.RIGHT, ImageUploads.read(right, "right"));
        enrollment.enroll(me.id(), images);
        return new FaceStatus(true);
    }
}
