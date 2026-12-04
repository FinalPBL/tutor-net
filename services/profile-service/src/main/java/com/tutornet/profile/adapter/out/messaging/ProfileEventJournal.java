package com.tutornet.profile.adapter.out.messaging;

import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.adapter.out.persistence.entity.SearchProfileRevisionEntity;
import com.tutornet.profile.adapter.out.persistence.repository.SearchProfileRevisionRepository;
import com.tutornet.profile.domain.profile.Profile;
import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.domain.shared.TutorVerificationDecided;
import com.tutornet.profile.domain.shared.Values.TeachingMode;
import com.tutornet.profile.platform.messaging.EventEnvelopeFactory;
import com.tutornet.profile.platform.persistence.outbox.OutboxService;
import java.util.HashMap;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "platform.messaging.outbox.enabled", havingValue = "true")
public class ProfileEventJournal implements EventJournal {
    private final OutboxService outbox;
    private final EventEnvelopeFactory factory;
    private final SearchProfileRevisionRepository revisions;
    private final String topic;

    public ProfileEventJournal(
            OutboxService outbox,
            EventEnvelopeFactory factory,
            SearchProfileRevisionRepository revisions,
            @Value("${profile.events-topic:profile.events.v1}") String topic) {
        this.outbox = outbox;
        this.factory = factory;
        this.revisions = revisions;
        this.topic = topic;
    }

    @Override
    public void append(ProfileChanged event) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", event.userId());
        if (event.updatedAt() != null) {
            payload.put("displayName", event.displayName());
            payload.put("avatarUrl", event.avatarUrl());
            payload.put("updatedAt", event.updatedAt());
        }
        outbox.enqueue(
                topic,
                event.userId().toString(),
                factory.create(
                        event.kind() == ProfileChanged.Kind.RATE ? "profile.rate.changed" : "profile.changed",
                        1,
                        null,
                        payload));
    }

    @Override
    public void appendDecision(TutorVerificationDecided event) {
        outbox.enqueue(
                topic, event.userId().toString(), factory.create("profile.tutor.verification.decided", 1, null, event));
    }

    @Override
    public void appendSearchSnapshot(Profile.State profile) {
        var row = revisions.findForUpdateByUserId(profile.userId())
                .orElseGet(() -> new SearchProfileRevisionEntity(profile.userId()));
        long revision = row.nextRevision();
        revisions.saveAndFlush(row);

        var snapshot = new LinkedHashMap<String, Object>();
        boolean visible = isPublicTutor(profile);
        snapshot.put("visible", visible);
        if (visible) {
            snapshot.put("fullName", profile.fullName());
            snapshot.put("bio", profile.bio());
            snapshot.put("areaIds", profile.areas().stream().map(Profile.Area::locationId).toList());
            snapshot.put("modes", modes(profile.tutor().teachingMode()));
            snapshot.put("rates", profile.rates().stream().map(rate -> {
                var value = new LinkedHashMap<String, Object>();
                value.put("amount", rate.amount().value());
                value.put("currency", "VND");
                value.put("billingUnit", rate.billingUnit().name());
                return value;
            }).toList());
        }
        var payload = new LinkedHashMap<String, Object>();
        payload.put("id", profile.userId());
        payload.put("revision", revision);
        payload.put("snapshot", snapshot);
        outbox.enqueue(
                "search.profile.v1",
                profile.userId().toString(),
                factory.create("search.profile.snapshot", 1, null, payload));
    }

    private static boolean isPublicTutor(Profile.State profile) {
        var tutor = profile.tutor();
        return tutor != null
                && profile.fullName() != null
                && tutor.teachingMode() != null
                && (!tutor.application() || tutor.verificationStatus()
                        == com.tutornet.profile.domain.shared.Values.VerificationStatus.VERIFIED);
    }

    private static List<String> modes(TeachingMode mode) {
        return mode == TeachingMode.BOTH ? List.of("ONLINE", "OFFLINE") : List.of(mode.name());
    }
}
