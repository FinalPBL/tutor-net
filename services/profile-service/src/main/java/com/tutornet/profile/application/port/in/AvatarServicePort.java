package com.tutornet.profile.application.port.in;

import com.tutornet.profile.application.port.out.UploadFile;
import java.time.*;
import java.util.*;

public interface AvatarServicePort {
    Object avatar(UUID user, UploadFile file);

    void deleteAvatar(UUID user);

    Object url(UUID user, UUID id);
}
