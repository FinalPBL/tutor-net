package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.in.command.Commands.*;
import com.tutornet.profile.application.port.in.dto.Responses.*;
import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.application.port.out.IdentityClient.AccessContext;
import com.tutornet.profile.application.port.out.Locations;
import com.tutornet.profile.application.port.out.ProfileQueries;
import com.tutornet.profile.application.port.out.ProfileRepository;
import com.tutornet.profile.domain.shared.DomainException;
import com.tutornet.profile.domain.shared.ProfileChanged;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService implements com.tutornet.profile.application.port.in.ProfileServicePort {
    private final ProfileRepository profiles;
    private final ProfileQueries queries;
    private final Locations locations;
    private final EventJournal events;

    private final java.time.Clock clock;

    public ProfileService(
            ProfileRepository profiles,
            ProfileQueries queries,
            Locations locations,
            EventJournal events,
            java.time.Clock clock) {
        this.clock = clock;
        this.profiles = profiles;
        this.queries = queries;
        this.locations = locations;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public Mine mine(UUID user, AccessContext access) {
        return queries.mine(user, access);
    }

    @Transactional(readOnly = true)
    public PublicTutor publicTutor(UUID user) {
        return queries.publicTutor(user);
    }

    @Transactional(readOnly = true)
    public PublicLearner publicLearner(UUID user) {
        return queries.publicLearner(user);
    }

    @Transactional(readOnly = true)
    public Mine adminDetail(UUID user) {
        return queries.adminDetail(user);
    }

    @Transactional
    public Mine patch(UUID user, ProfilePatch c, AccessContext access) {
        boolean learner = access.permits("LEARNER");
        boolean tutor = access.permits("TUTOR");
        if (c.learner().present() && !learner) {
            throw new ApiException(403, "FORBIDDEN", "Role required", "learner");
        }
        if (c.tutor().present() && !learner && !tutor) {
            throw new ApiException(403, "FORBIDDEN", "Role required", "tutor");
        }
        var p = profiles.lock(user);
        var now = Instant.now(clock);
        if (c.fullName().present()) p.rename(c.fullName().value(), now);
        if (c.bio().present()) p.biography(c.bio().value());
        if (c.locationId().present()) {
            locations.require(c.locationId().value());
            p.locate(c.locationId().value());
        }
        if (c.learner().present() && !c.learner().value().empty()) {
            var old = p.snapshot().learner();
            p.learner(c.learner().value().currentGrade().or(old == null ? null : old.currentGrade()), now);
        }
        if (c.tutor().present() && !c.tutor().value().empty()) {
            var old = p.snapshot().tutor();
            var t = c.tutor().value();
            try {
                p.tutor(
                        t.experienceYears().or(old == null ? null : old.experienceYears()),
                        t.teachingMode().or(old == null ? null : old.teachingMode()),
                        !tutor,
                        now);
            } catch (DomainException e) {
                throw new DomainException(e.code(), e.getMessage(), "tutor." + e.field());
            }
        }
        p.touch(now);
        p.changed(ProfileChanged.Kind.PROFILE);
        profiles.save(p);
        p.events().forEach(events::append);
        events.appendSearchSnapshot(p.snapshot());
        return queries.mine(user, access);
    }
}
