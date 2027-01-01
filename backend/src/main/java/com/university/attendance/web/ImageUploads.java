package com.university.attendance.web;

import java.io.IOException;
import java.util.Set;
import org.springframework.web.multipart.MultipartFile;

/** Shared validation for uploaded camera frames. */
final class ImageUploads {
    private static final long MAX_BYTES = 2L * 1024 * 1024;
    private static final Set<String> TYPES = Set.of("image/jpeg", "image/png");

    private ImageUploads() {}

    static byte[] read(MultipartFile file, String name) throws IOException {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw ApiException.badRequest(name + " must be a non-empty image of at most 2 MB");
        }
        if (file.getContentType() == null || !TYPES.contains(file.getContentType())) {
            throw ApiException.badRequest(name + " must be image/jpeg or image/png");
        }
        return file.getBytes();
    }
}
