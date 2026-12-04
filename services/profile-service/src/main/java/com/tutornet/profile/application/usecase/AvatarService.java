package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.application.port.out.FileLifecycle;
import com.tutornet.profile.application.port.out.ProfileQueries;
import com.tutornet.profile.application.port.out.ProfileRepository;
import com.tutornet.profile.application.port.out.UploadFile;
import com.tutornet.profile.domain.shared.Values.ObjectKey;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AvatarService implements com.tutornet.profile.application.port.in.AvatarServicePort {
    private final ProfileRepository profiles;
    private final ProfileQueries queries;
    private final EventJournal events;
    private final FileLifecycle storage;

    private final java.time.Clock clock;

    public AvatarService(
            ProfileRepository profiles,
            ProfileQueries queries,
            EventJournal events,
            FileLifecycle storage,
            java.time.Clock clock) {
        this.clock = clock;
        this.profiles = profiles;
        this.queries = queries;
        this.events = events;
        this.storage = storage;
    }

    @Transactional
    public Object avatar(UUID user, UploadFile file) {
        var p = profiles.lock(user);
        var key = storage.upload(user, file, false, p.snapshot().avatarObjectKey());
        p.avatar(new ObjectKey(key), Instant.now(clock));
        profiles.save(p);
        p.events().forEach(events::append);
        events.appendSearchSnapshot(p.snapshot());
        return new com.tutornet.profile.application.port.in.dto.Responses.Avatar(
                "/api/v1/profiles/" + user + "/avatar");
    }

    @Transactional
    public void deleteAvatar(UUID user) {
        var p = profiles.lock(user);
        String old = p.snapshot().avatarObjectKey();
        p.avatar(null, Instant.now(clock));
        profiles.save(p);
        storage.deleteAfterCommit(old);
        p.events().forEach(events::append);
        events.appendSearchSnapshot(p.snapshot());
    }

    @Transactional(readOnly = true)
    public Object url(UUID user, UUID id) {
        return storage.url(queries.fileKey(user, id));
    }
}
