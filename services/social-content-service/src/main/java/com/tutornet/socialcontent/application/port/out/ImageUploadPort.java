package com.tutornet.socialcontent.application.port.out;

import java.time.Duration;
import java.util.UUID;

public interface ImageUploadPort {
    record UploadUrl(String objectKey, String url, String contentType, Duration expiresIn) {}

    UploadUrl createUploadUrl(UUID ownerId, String contentType, long contentLength);

    void requireStoredImage(String objectKey);

    String createReadUrl(String objectKey);
}
