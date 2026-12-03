package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.in.AccessServicePort;
import com.tutornet.profile.application.port.in.ProfileDirectoryPort;
import com.tutornet.profile.application.port.out.IdentityClient;
import com.tutornet.profile.application.port.out.ProfileQueries;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileDirectoryService implements ProfileDirectoryPort {
    private final AccessServicePort access;
    private final IdentityClient identity;
    private final ProfileQueries profiles;

    public ProfileDirectoryService(AccessServicePort access, IdentityClient identity, ProfileQueries profiles) {
        this.access = access;
        this.identity = identity;
        this.profiles = profiles;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProfileCard> visibleProfiles(UUID viewer, List<UUID> candidates) {
        access.reader(viewer);
        return candidates.stream().distinct().flatMap(this::visibleCard).toList();
    }

    private Stream<ProfileCard> visibleCard(UUID userId) {
        var account = identity.fetch(userId);
        if (account.permits("TUTOR")) {
            var tutor = whenVisible(() -> profiles.publicTutor(userId));
            if (tutor != null) return Stream.of(new ProfileCard(userId, tutor.fullName(), tutor.avatarUrl(), "TUTOR"));
        }
        if (account.permits("LEARNER")) {
            var learner = whenVisible(() -> profiles.publicLearner(userId));
            if (learner != null) {
                return Stream.of(new ProfileCard(userId, learner.fullName(), learner.avatarUrl(), "LEARNER"));
            }
        }
        return Stream.empty();
    }

    private static <T> T whenVisible(Supplier<T> read) {
        try {
            return read.get();
        } catch (ApiException error) {
            if (error.status == 404) return null;
            throw error;
        }
    }
}
