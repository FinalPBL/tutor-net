package com.tutornet.profile.application.port.in;

import com.tutornet.profile.application.port.out.IdentityClient;
import java.util.UUID;

public interface AccessServicePort {
    IdentityClient.AccessContext owner(UUID id, String role);

    void reader(UUID id);

    void visibleOwner(UUID id, String role);
}
