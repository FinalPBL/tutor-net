package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.out.IdentityClient;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class AccessService implements com.tutornet.profile.application.port.in.AccessServicePort {
    private final IdentityClient client;

    public AccessService(IdentityClient client) {
        this.client = client;
    }

    public IdentityClient.AccessContext owner(UUID id, String role) {
        var access = client.fetch(id);
        if (!Boolean.TRUE.equals(access.accountEnabled()) || (role != null && !access.permits(role)))
            throw new ApiException(403, "FORBIDDEN", "Account or role is not permitted");
        return access;
    }

    public void reader(UUID id) {
        var access = owner(id, null);
        if (!access.permits("LEARNER") && !access.permits("TUTOR"))
            throw new ApiException(403, "FORBIDDEN", "Learner or Tutor role required");
    }

    public void visibleOwner(UUID id, String role) {
        if (!client.fetch(id).permits(role)) throw ApiException.missing();
    }
}
