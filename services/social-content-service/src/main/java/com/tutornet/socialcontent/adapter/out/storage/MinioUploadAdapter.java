package com.tutornet.socialcontent.adapter.out.storage;

import com.tutornet.socialcontent.application.port.out.ObjectUploadPort;
import com.tutornet.socialcontent.platform.storage.MinioPresigner;
import org.springframework.stereotype.Component;

@Component
public class MinioUploadAdapter implements ObjectUploadPort {
    private final MinioPresigner presigner;

    public MinioUploadAdapter(MinioPresigner presigner) {
        this.presigner = presigner;
    }

    @Override
    public String createUploadUrl(String objectKey, String contentType) {
        return presigner.presignPut(objectKey, contentType);
    }
}
