package com.tutornet.profile.support;

public class TestUpload extends org.springframework.mock.web.MockMultipartFile
        implements com.tutornet.profile.application.port.out.UploadFile {
    public TestUpload(String name, String filename, String contentType, byte[] bytes) {
        super(name, filename, contentType, bytes);
    }
}
