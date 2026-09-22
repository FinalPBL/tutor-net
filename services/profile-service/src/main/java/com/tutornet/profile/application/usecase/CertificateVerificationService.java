package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.port.out.CertificateRepository;
import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.application.port.out.ProfileQueries;
import com.tutornet.profile.application.port.out.ProfileRepository;
import com.tutornet.profile.domain.shared.Values.VerificationStatus;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CertificateVerificationService
        implements com.tutornet.profile.application.port.in.CertificateVerificationServicePort {
    private final ProfileRepository profiles;
    private final CertificateRepository certificates;
    private final ProfileQueries queries;
    private final EventJournal events;

    private final java.time.Clock clock;

    public CertificateVerificationService(
            ProfileRepository profiles,
            CertificateRepository certificates,
            ProfileQueries queries,
            EventJournal events,
            java.time.Clock clock) {
        this.clock = clock;
        this.profiles = profiles;
        this.certificates = certificates;
        this.queries = queries;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public Object list(int page, int size, String status) {
        return queries.adminList(true, page, size, status);
    }

    @Transactional(readOnly = true)
    public Object certificate(UUID id) {
        return queries.adminCertificate(id);
    }

    @Transactional
    public Object decide(UUID actor, UUID user, UUID id, VerificationStatus status) {
        var p = profiles.lock(user);
        p.requireTutor();
        var c = certificates.owned(p.requireTutor().id(), id);
        c.decide(status, actor, Instant.now(clock));
        certificates.save(c);
        events.append(c.changed(user));
        return queries.adminCertificate(id);
    }

    @Transactional
    public Object requestAgain(UUID user, UUID id) {
        var p = profiles.lock(user);
        p.requireTutor();
        var c = certificates.owned(p.requireTutor().id(), id);
        c.resubmit(Instant.now(clock));
        certificates.save(c);
        events.append(c.changed(user));
        return new com.tutornet.profile.application.port.in.dto.Responses.Verification("PENDING");
    }
}
