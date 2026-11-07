package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.port.out.UploadFile;
import java.io.IOException;
import org.springframework.web.multipart.MultipartFile;

public record WebUpload(MultipartFile file) implements UploadFile {
    public boolean isEmpty() {
        return file.isEmpty();
    }

    public long getSize() {
        return file.getSize();
    }

    public byte[] getBytes() throws IOException {
        return file.getBytes();
    }

    public String getContentType() {
        return file.getContentType();
    }
}
