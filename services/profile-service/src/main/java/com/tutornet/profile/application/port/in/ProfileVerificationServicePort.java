package com.tutornet.profile.application.port.in;

import com.tutornet.profile.domain.shared.Values.VerificationStatus;
import java.time.*;
import java.util.*;

public interface ProfileVerificationServicePort {
    Object list(int page, int size, String status);

    Object decide(UUID actor, UUID user, VerificationStatus status);

    Object requestAgain(UUID user);
}
