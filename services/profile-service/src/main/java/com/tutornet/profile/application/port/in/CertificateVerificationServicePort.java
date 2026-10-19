package com.tutornet.profile.application.port.in;

import com.tutornet.profile.domain.shared.Values.VerificationStatus;
import java.time.*;
import java.util.*;

public interface CertificateVerificationServicePort {
    Object list(int page, int size, String status);

    Object certificate(UUID id);

    Object decide(UUID actor, UUID user, UUID id, VerificationStatus status);

    Object requestAgain(UUID user, UUID id);
}
