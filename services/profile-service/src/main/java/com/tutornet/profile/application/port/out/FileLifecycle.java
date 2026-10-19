package com.tutornet.profile.application.port.out;

import java.util.*;

public interface FileLifecycle {
    String upload(UUID user, UploadFile file, boolean certificate, String old);

    void deleteAfterCommit(String key);

    com.tutornet.profile.application.port.in.dto.Responses.FileUrl url(String key);
}
