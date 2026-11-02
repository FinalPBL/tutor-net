package com.tutornet.socialcontent.application.port.out;

public interface ObjectUploadPort {
    String createUploadUrl(String objectKey, String contentType);
}
