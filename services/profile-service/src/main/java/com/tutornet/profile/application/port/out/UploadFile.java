package com.tutornet.profile.application.port.out;

import java.io.IOException;

public interface UploadFile {
    boolean isEmpty();

    long getSize();

    byte[] getBytes() throws IOException;

    String getContentType();
}
