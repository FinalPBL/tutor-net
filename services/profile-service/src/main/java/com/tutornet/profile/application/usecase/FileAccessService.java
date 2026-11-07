package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.in.*;
import com.tutornet.profile.application.port.out.IdentityClient;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class FileAccessService implements FileAccessPort {
    private final AccessServicePort policy;
    private final IdentityClient identity;
    private final ProfileServicePort profiles;

    public FileAccessService(AccessServicePort policy, IdentityClient identity, ProfileServicePort profiles) {
        this.policy = policy;
        this.identity = identity;
        this.profiles = profiles;
    }

    public void view(UUID viewer, UUID target, boolean certificate) {
        if (viewer != null) {
            var a = policy.owner(viewer, null);
            if (viewer.equals(target) || a.permits("ADMIN")) return;
        }
        var access = identity.fetch(target);
        if (access.permits("TUTOR")) {
            try {
                profiles.publicTutor(target);
                return;
            } catch (ApiException e) {
                if (certificate || e.status != 404) throw e;
            }
        }
        if (!certificate && viewer != null && access.permits("LEARNER")) {
            policy.reader(viewer);
            profiles.publicLearner(target);
            return;
        }
        throw ApiException.missing();
    }
}
