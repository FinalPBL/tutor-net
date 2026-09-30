package com.tutornet.profile.application.port.in;

import com.tutornet.profile.application.port.in.command.Commands.*;
import com.tutornet.profile.application.port.in.dto.Responses.*;
import com.tutornet.profile.application.port.out.IdentityClient.AccessContext;
import java.time.*;
import java.util.*;

public interface ProfileServicePort {
    Mine mine(UUID user, AccessContext access);

    PublicTutor publicTutor(UUID user);

    PublicLearner publicLearner(UUID user);

    Mine adminDetail(UUID user);

    Mine patch(UUID user, ProfilePatch c, AccessContext access);
}
