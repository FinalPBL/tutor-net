package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.in.*;
import com.tutornet.profile.application.port.in.dto.Responses.PublicTutor;
import com.tutornet.profile.application.port.out.IdentityClient;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class InternalProjectionService implements InternalProjectionPort {
    private final IdentityClient identity;
    private final ProfileServicePort profiles;

    public InternalProjectionService(IdentityClient identity, ProfileServicePort profiles) {
        this.identity = identity;
        this.profiles = profiles;
    }

    @Override
    public Author author(UUID userId) {
        var access = identity.fetch(userId);
        if (!access.permits("LEARNER") && !access.permits("TUTOR")) {
            return new Author(null, null, null);
        }
        var profile = profiles.mine(userId, access);
        return new Author(profile.fullName(), profile.avatarUrl(), profile.updatedAt());
    }

    public Projection get(UUID userId) {
        var access = identity.fetch(userId);
        PublicTutor tutor = null;
        if (access.permits("TUTOR")) {
            try {
                tutor = profiles.publicTutor(userId);
            } catch (ApiException e) {
                if (e.status != 404) throw e;
            }
        }
        return new Projection(userId, tutor != null, tutor);
    }
}
