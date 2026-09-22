package com.tutornet.profile.application.port.out;

import com.tutornet.profile.domain.profile.Profile;
import java.util.UUID;

public interface ProfileRepository {
    Profile lock(UUID user);

    void save(Profile profile);

    boolean provision(Profile profile);
}
