package com.tutornet.profile.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tutornet.profile.application.port.in.command.CreatedEvent;
import com.tutornet.profile.application.port.in.command.ProvisionedEvent;
import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.application.port.out.ProfileRepository;
import com.tutornet.profile.domain.profile.Profile;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProvisioningServiceTest {
    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final EventJournal events = mock(EventJournal.class);
    private final ProvisioningService service =
            new ProvisioningService(profiles, events, java.time.Clock.systemUTC(), UUID::randomUUID);
    private final UUID user = UUID.randomUUID();

    @Test
    void createdEventCreatesPendingCommonProfileOnce() {
        when(profiles.provision(any(Profile.class))).thenReturn(true);

        service.provision(new CreatedEvent(
                UUID.randomUUID(),
                "identity.user.created",
                1,
                "identity-service",
                null,
                Instant.now(),
                null,
                null,
                new CreatedEvent.Data(user)));

        var captured = org.mockito.ArgumentCaptor.forClass(Profile.class);
        verify(profiles).provision(captured.capture());
        verify(events).append(any());
        assertThat(captured.getValue().snapshot().fullName()).isNull();
    }

    @Test
    void legacyProvisionedEventCompletesPendingProfileButDoesNotOverwriteName() {
        var pending = Profile.provision(UUID.randomUUID(), user, null, Instant.now(), UUID::randomUUID);
        when(profiles.provision(any(Profile.class))).thenReturn(false);
        when(profiles.lock(user)).thenReturn(pending);

        service.provision(new ProvisionedEvent(
                UUID.randomUUID(),
                "identity.user.provisioned",
                1,
                "identity-service",
                null,
                Instant.now(),
                null,
                null,
                new ProvisionedEvent.Data(user, "Identity Name")));
        assertThat(pending.snapshot().fullName()).isEqualTo("Identity Name");
        verify(profiles).save(pending);

        reset(profiles, events);
        var edited = Profile.provision(UUID.randomUUID(), user, "Edited Name", Instant.now(), UUID::randomUUID);
        when(profiles.provision(any(Profile.class))).thenReturn(false);
        when(profiles.lock(user)).thenReturn(edited);
        service.provision(new ProvisionedEvent(
                UUID.randomUUID(),
                "identity.user.provisioned",
                1,
                "identity-service",
                null,
                Instant.now(),
                null,
                null,
                new ProvisionedEvent.Data(user, "Identity Name")));
        assertThat(edited.snapshot().fullName()).isEqualTo("Edited Name");
        verify(profiles, never()).save(any());
        verifyNoInteractions(events);
    }
}
