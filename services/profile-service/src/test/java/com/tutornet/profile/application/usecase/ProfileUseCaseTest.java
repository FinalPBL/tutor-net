package com.tutornet.profile.application.usecase;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.tutornet.profile.application.port.in.command.Commands.*;
import com.tutornet.profile.application.port.in.command.PatchField;
import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.application.port.out.IdentityClient;
import com.tutornet.profile.application.port.out.Locations;
import com.tutornet.profile.application.port.out.ProfileQueries;
import com.tutornet.profile.application.port.out.ProfileRepository;
import com.tutornet.profile.domain.profile.Profile;
import com.tutornet.profile.domain.shared.DomainException;
import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.domain.shared.Values.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ProfileUseCaseTest {
    ProfileRepository repo = mock(ProfileRepository.class);
    ProfileQueries queries = mock(ProfileQueries.class);
    Locations locations = mock(Locations.class);
    EventJournal journal = mock(EventJournal.class);
    ProfileService service = new ProfileService(repo, queries, locations, journal, java.time.Clock.systemUTC());
    final UUID user = UUID.randomUUID();

    IdentityClient.AccessContext access(String role) {
        return new IdentityClient.AccessContext(user, Set.of(role), true, 1L);
    }

    Profile profile() {
        var p = Profile.provision(UUID.randomUUID(), user, "A", Instant.now(), UUID::randomUUID);
        p.tutor(0, TeachingMode.ONLINE, Instant.now());
        p.biography("bio");
        return Profile.restore(p.snapshot(), UUID::randomUUID);
    }

    @Test
    void pendingProfileCanBeCompletedByOwnerFullNamePatch() {
        var p = Profile.provision(UUID.randomUUID(), user, null, Instant.now(), UUID::randomUUID);
        p = Profile.restore(p.snapshot(), UUID::randomUUID);
        when(repo.lock(user)).thenReturn(p);
        when(queries.mine(user, access("TUTOR"))).thenReturn(null);

        service.patch(
                user,
                new ProfilePatch(
                        PatchField.of("Completed Name"),
                        PatchField.absent(),
                        PatchField.absent(),
                        PatchField.absent(),
                        PatchField.absent()),
                access("TUTOR"));

        assertThat(p.snapshot().fullName()).isEqualTo("Completed Name");
        verify(repo).save(p);
        assertProfileChanged(user, p, "Completed Name");
    }

    @Test
    void absentFieldRetainsValueWhileNullClearsIt() {
        var p = profile();
        when(repo.lock(user)).thenReturn(p);
        service.patch(
                user,
                new ProfilePatch(
                        PatchField.absent(),
                        PatchField.absent(),
                        PatchField.absent(),
                        PatchField.absent(),
                        PatchField.absent()),
                access("TUTOR"));
        assertThat(p.snapshot().bio()).isEqualTo("bio");
        assertProfileChanged(user, p, "A");
        reset(journal);
        p = Profile.restore(p.snapshot(), UUID::randomUUID);
        when(repo.lock(user)).thenReturn(p);
        service.patch(
                user,
                new ProfilePatch(
                        PatchField.absent(),
                        PatchField.of(null),
                        PatchField.absent(),
                        PatchField.absent(),
                        PatchField.absent()),
                access("TUTOR"));
        assertThat(p.snapshot().bio()).isNull();
        assertProfileChanged(user, p, "A");
    }

    @Test
    void roleFailureNeverLoadsOrSavesAggregate() {
        var c = new ProfilePatch(
                PatchField.absent(),
                PatchField.absent(),
                PatchField.absent(),
                PatchField.absent(),
                PatchField.of(new TutorPatch(PatchField.of(0), PatchField.of(TeachingMode.ONLINE))));
        assertThatThrownBy(() -> service.patch(user, c, access("ADMIN")))
                .isInstanceOf(com.tutornet.profile.application.error.ApiException.class);
        verifyNoInteractions(repo, journal);
    }

    @Test
    void nestedDomainFailureDoesNotSaveOrAppendEvent() {
        when(repo.lock(user)).thenReturn(profile());
        var c = new ProfilePatch(
                PatchField.of("Changed"),
                PatchField.absent(),
                PatchField.absent(),
                PatchField.absent(),
                PatchField.of(new TutorPatch(PatchField.of(-1), PatchField.absent())));
        assertThatThrownBy(() -> service.patch(user, c, access("TUTOR"))).isInstanceOf(DomainException.class);
        verify(repo, never()).save(any());
        verifyNoInteractions(journal);
    }

    private void assertProfileChanged(UUID userId, Profile profile, String displayName) {
        var event = ArgumentCaptor.forClass(ProfileChanged.class);
        verify(journal).append(event.capture());
        assertThat(event.getValue())
                .isEqualTo(new ProfileChanged(
                        userId,
                        ProfileChanged.Kind.PROFILE,
                        displayName,
                        null,
                        profile.snapshot().updatedAt()));
    }
}
