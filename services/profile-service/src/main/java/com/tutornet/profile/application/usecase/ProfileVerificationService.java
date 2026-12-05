package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.application.port.out.ProfileQueries;
import com.tutornet.profile.application.port.out.ProfileRepository;
import com.tutornet.profile.domain.shared.TutorVerificationDecided;
import com.tutornet.profile.domain.shared.Values.VerificationStatus;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileVerificationService
        implements com.tutornet.profile.application.port.in.ProfileVerificationServicePort {
    private final ProfileRepository profiles;
    private final ProfileQueries queries;
    private final EventJournal events;

    private final java.time.Clock clock;

    public ProfileVerificationService(
            ProfileRepository profiles, ProfileQueries queries, EventJournal events, java.time.Clock clock) {
        this.clock = clock;
        this.profiles = profiles;
        this.queries = queries;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public Object list(int page, int size, String status) {
        return queries.adminList(false, page, size, status);
    }

    @Transactional
    public Object decide(UUID actor, UUID user, VerificationStatus status) {
        var p = profiles.lock(user);
        var decidedAt = clock.instant();
        p.decide(status, decidedAt);
        profiles.save(p);
        events.appendDecision(new TutorVerificationDecided(user, status, actor, decidedAt));
        p.events().forEach(events::append);
        events.appendSearchSnapshot(p.snapshot());
        return queries.adminDetail(user);
    }

    @Transactional
    public Object requestAgain(UUID user) {
        var p = profiles.lock(user);
        p.requireTutor();
        p.resubmit(Instant.now(clock));
        profiles.save(p);
        p.events().forEach(events::append);
        events.appendSearchSnapshot(p.snapshot());
        return new com.tutornet.profile.application.port.in.dto.Responses.Verification("PENDING");
    }
}
