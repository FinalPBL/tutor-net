package com.tutornet.profile.application.port.out;

import com.tutornet.profile.application.port.in.dto.Responses.*;
import com.tutornet.profile.application.port.out.IdentityClient.AccessContext;
import java.util.*;

public interface ProfileQueries {
    Mine mine(UUID user, AccessContext access);

    PublicTutor publicTutor(UUID user);

    PublicLearner publicLearner(UUID user);

    Mine adminDetail(UUID user);

    Object list(UUID user, boolean education, UUID child);

    Object rates(UUID user);

    Object areas(UUID user);

    Object adminList(boolean certificates, int page, int size, String status);

    Object adminCertificate(UUID id);

    Object certificates(UUID user, UUID id);

    Object rate(UUID user, String unit);

    String fileKey(UUID user, UUID certificate);
}
