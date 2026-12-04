package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.port.in.command.CreatedEvent;
import com.tutornet.profile.application.port.in.command.InvalidEventException;
import com.tutornet.profile.application.port.in.command.ProvisionedEvent;
import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.application.port.out.ProfileRepository;
import com.tutornet.profile.domain.profile.Profile;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProvisioningService implements com.tutornet.profile.application.port.in.ProvisioningServicePort {
    private final ProfileRepository profiles;
    private final EventJournal events;

    private final java.time.Clock clock;
    private final java.util.function.Supplier<UUID> ids;

    public ProvisioningService(
            ProfileRepository profiles,
            EventJournal events,
            java.time.Clock clock,
            java.util.function.Supplier<UUID> ids) {
        this.clock = clock;
        this.ids = ids;
        this.profiles = profiles;
        this.events = events;
    }

    @Transactional
    public void provision(ProvisionedEvent event) {
        if (event == null || event.payload() == null || event.payload().userId() == null)
            throw new InvalidEventException();
        event.validate(event.payload().userId().toString());
        var p = Profile.provision(
                ids.get(), event.payload().userId(), event.payload().fullName(), Instant.now(clock), ids);
        if (profiles.provision(p)) {
            p.events().forEach(events::append);
            events.appendSearchSnapshot(p.snapshot());
            return;
        }
        var existing = profiles.lock(event.payload().userId());
        if (existing.snapshot().fullName() == null) {
            var now = Instant.now(clock);
            existing.rename(event.payload().fullName(), now);
            existing.touch(now);
            existing.changed(com.tutornet.profile.domain.shared.ProfileChanged.Kind.PROFILE);
            profiles.save(existing);
            existing.events().forEach(events::append);
            events.appendSearchSnapshot(existing.snapshot());
        }
    }

    @Transactional
    public void provision(CreatedEvent event) {
        if (event == null || event.payload() == null || event.payload().userId() == null)
            throw new InvalidEventException();
        event.validate(event.payload().userId().toString());
        var p = Profile.provision(ids.get(), event.payload().userId(), null, Instant.now(clock), ids);
        if (profiles.provision(p)) {
            p.events().forEach(events::append);
            events.appendSearchSnapshot(p.snapshot());
        }
    }
}
