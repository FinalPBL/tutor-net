package com.tutornet.profile.application.port.in;

import java.util.UUID;

public interface FileAccessPort {
    void view(UUID viewer, UUID target, boolean certificate);
}
