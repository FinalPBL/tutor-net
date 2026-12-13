package com.tutornet.search.feature;

import static com.tutornet.search.support.SearchFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tutornet.search.adapter.in.messaging.*;
import com.tutornet.search.adapter.projection.ProjectionCodec;
import com.tutornet.search.application.port.in.ProjectionOperations;
import com.tutornet.search.domain.*;
import java.time.Instant;
import java.util.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

class SearchConsumersTest {
    private static final Instant OCCURRED = Instant.parse("2026-12-02T08:00:00Z");
    private final com.fasterxml.jackson.databind.ObjectMapper json = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();
    private final ProjectionOperations operations = mock(ProjectionOperations.class);
    private final SearchProjectionConsumer consumer =
            new SearchProjectionConsumer(json, new ProjectionCodec(json), operations);

    @Test
    void invalidVersionsRoutesAndKeysNeverReachProjection() throws Exception {
        for (var mutation : List.of(
                Map.<String, Object>of("eventVersion", 2),
                Map.<String, Object>of("eventVersion", 4294967297L),
                Map.<String, Object>of("eventVersion", 1.5),
                Map.<String, Object>of("producer", "identity-service"),
                Map.<String, Object>of("eventType", "profile.changed"),
                Map.<String, Object>of("occurredAt", "invalid"),
                Map.<String, Object>of("eventId", "invalid"))) {
            var event = event();
            event.putAll(mutation);
            assertThatThrownBy(
                            () -> consumer.consume(record(ProjectionSource.PROFILE.topic(), TUTOR.toString(), event)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> consumer.consume(record("profile.events.v1", TUTOR.toString(), event())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumer.consume(record(ProjectionSource.PROFILE.topic(), SECOND.toString(), event())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumer.consume(
                        new ConsumerRecord<>(ProjectionSource.PROFILE.topic(), 0, 0, TUTOR.toString(), null)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(operations);
    }

    @Test
    void validVersionedEventsUseTheirSourceRevision() throws Exception {
        consumer.consume(record(ProjectionSource.PROFILE.topic(), TUTOR.toString(), event()));
        verify(operations).apply(new ProjectionChange(TUTOR, ProjectionSource.PROFILE, 7, profile()));
    }

    @Test
    void acceptsDedicatedOpportunitySnapshotEnvelopeAndRejectsNonPositiveRevision() throws Exception {
        UUID opportunityId = UUID.randomUUID();
        var dedicated = event();
        dedicated.put("producer", "marketplace-service");
        dedicated.put("eventType", "search.opportunity.snapshot");
        dedicated.put("payload", Map.of("id", opportunityId, "revision", 12, "snapshot", opportunity("OPEN")));

        consumer.consume(record(ProjectionSource.OPPORTUNITY.topic(), opportunityId.toString(), dedicated));

        verify(operations)
                .apply(new ProjectionChange(opportunityId, ProjectionSource.OPPORTUNITY, 12, opportunity("OPEN")));
        reset(operations);
        dedicated.put("payload", Map.of("id", opportunityId, "revision", 0, "snapshot", opportunity("OPEN")));
        assertThatThrownBy(() -> consumer.consume(
                        record(ProjectionSource.OPPORTUNITY.topic(), opportunityId.toString(), dedicated)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(operations);
    }

    @Test
    void legacyNotificationsOnlyTriggerRefetchForTheActualProfileContract() throws Exception {
        var legacy = new ProfileNotificationConsumer(json, operations);
        for (String type : List.of("profile.changed", "profile.rate.changed")) {
            var event = event();
            event.put("eventType", type);
            event.put("payload", Map.of("userId", TUTOR));
            legacy.consume(record("profile.events.v1", TUTOR.toString(), event));
        }
        verify(operations, times(2)).refreshProfile(TUTOR);
        reset(operations);
        assertThatThrownBy(() -> legacy.consume(record("profile.events.v1", TUTOR.toString(), event())))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(operations);
    }

    @Test
    void skillNotificationsRefetchBothMutationsAndIgnoreCatalogEvents() throws Exception {
        var skills = new SkillNotificationConsumer(json, operations);
        var event = event();
        event.put("producer", "skill-service");
        event.put("payload", Map.of("tutorUserId", TUTOR));
        for (String type : List.of("skill.tutor.capability.updated", "skill.tutor.skills.updated")) {
            event.put("eventType", type);
            skills.consume(record("skill.events", TUTOR.toString(), event));
        }
        verify(operations, times(2)).refreshSkills(TUTOR);
        reset(operations);
        event.put("eventType", "skill.subject.updated");
        event.put("payload", Map.of("subjectId", MATH));
        skills.consume(record("skill.events", MATH.toString(), event));
        verifyNoInteractions(operations);
    }

    @Test
    void invalidSkillNotificationsCannotRefreshAnyTutor() throws Exception {
        var skills = new SkillNotificationConsumer(json, operations);
        var valid = event();
        valid.put("producer", "skill-service");
        valid.put("eventType", "skill.tutor.capability.updated");
        valid.put("payload", Map.of("tutorUserId", TUTOR));
        for (var mutation : List.of(
                Map.<String, Object>of("producer", "profile-service"),
                Map.<String, Object>of("eventVersion", 2),
                Map.<String, Object>of("eventVersion", 1.5),
                Map.<String, Object>of("eventVersion", 4294967297L),
                Map.<String, Object>of("eventId", "invalid"),
                Map.<String, Object>of("occurredAt", "invalid"),
                Map.<String, Object>of("payload", Map.of("tutorUserId", SECOND)))) {
            var bad = new HashMap<>(valid);
            bad.putAll(mutation);
            assertThatThrownBy(() -> skills.consume(record("skill.events", TUTOR.toString(), bad)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> skills.consume(record("search.skills.v1", TUTOR.toString(), valid)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> skills.consume(new ConsumerRecord<>("skill.events", 0, 0, TUTOR.toString(), null)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(operations);
    }

    @Test
    void reviewReputationIsStoredDirectlyAndOtherReviewEventsAreIgnored() throws Exception {
        var reviews = new ReviewNotificationConsumer(json, operations);
        var event = ownerEvent("review-service", "reputation.updated");
        event.put(
                "payload",
                Map.of("tutorUserId", TUTOR, "averageRating", 4.5, "reviewCount", 2, "updatedAt", Instant.now()));
        reviews.consume(record("review.events.v1", TUTOR.toString(), event));
        verify(operations)
                .replaceReputation(TUTOR, OCCURRED, new ProjectionData.Reputation(new java.math.BigDecimal("4.5"), 2));

        event.put("payload", Map.of("tutorUserId", TUTOR, "averageRating", 0, "reviewCount", 0));
        reviews.consume(record("review.events.v1", TUTOR.toString(), event));
        verify(operations).replaceReputation(TUTOR, OCCURRED, new ProjectionData.Reputation(null, 0));

        reset(operations);
        event.put("eventType", "review.created");
        event.put("payload", Map.of("reviewId", UUID.randomUUID(), "tutorUserId", TUTOR));
        reviews.consume(record("review.events.v1", TUTOR.toString(), event));
        verifyNoInteractions(operations);
    }

    @Test
    void invalidReviewEventsCannotChangeReputation() throws Exception {
        var reviews = new ReviewNotificationConsumer(json, operations);
        var valid = ownerEvent("review-service", "reputation.updated");
        valid.put("payload", Map.of("tutorUserId", TUTOR, "averageRating", 4, "reviewCount", 1));
        for (var mutation : List.of(
                Map.<String, Object>of("producer", "marketplace-service"),
                Map.<String, Object>of("eventVersion", 2),
                Map.<String, Object>of("payload", Map.of("tutorUserId", SECOND, "averageRating", 4, "reviewCount", 1)),
                Map.<String, Object>of("payload", Map.of("tutorUserId", TUTOR, "reviewCount", 1)),
                Map.<String, Object>of(
                        "payload", Map.of("tutorUserId", TUTOR, "averageRating", 9, "reviewCount", 1)))) {
            var bad = new HashMap<>(valid);
            bad.putAll(mutation);
            assertThatThrownBy(() -> reviews.consume(record("review.events.v1", TUTOR.toString(), bad)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> reviews.consume(record("search.reputation.v1", TUTOR.toString(), valid)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(operations);
    }

    @Test
    void marketplaceOpportunityEventsMapWithoutInventingMissingFields() throws Exception {
        var marketplace = new MarketplaceNotificationConsumer(json, operations);
        UUID id = UUID.randomUUID();
        Instant created = Instant.parse("2026-12-01T10:15:30Z");
        var payload = new HashMap<String, Object>(Map.of(
                "opportunityId",
                id,
                "learnerUserId",
                SECOND,
                "status",
                "OPEN",
                "subjectId",
                MATH,
                "title",
                "Math grade 10",
                "teachingMode",
                "BOTH",
                "feeNegotiable",
                false,
                "feeAmount",
                200000,
                "feeUnit",
                "SESSION",
                "createdAt",
                created));
        payload.put("province", "Da Nang");
        var event = ownerEvent("marketplace-service", "marketplace.opportunity.created");
        event.put("payload", payload);
        marketplace.consume(record("marketplace.events.v1", id.toString(), event));
        verify(operations)
                .replaceOpportunity(
                        id,
                        OCCURRED,
                        new ProjectionData.Opportunity(
                                "OPEN",
                                "Math grade 10",
                                MATH,
                                null,
                                List.of(),
                                List.of("ONLINE", "OFFLINE"),
                                null,
                                List.of(),
                                created,
                                null));

        event.put("eventType", "marketplace.opportunity.cancelled");
        event.put("payload", Map.of("opportunityId", id, "learnerUserId", SECOND));
        marketplace.consume(record("marketplace.events.v1", id.toString(), event));
        verify(operations)
                .replaceOpportunity(
                        id,
                        OCCURRED,
                        new ProjectionData.Opportunity(
                                "DELETED", null, null, null, null, null, null, null, null, null));

        event.put("eventType", "marketplace.offer.accepted");
        event.put(
                "payload",
                Map.of(
                        "opportunityId",
                        id,
                        "offerId",
                        UUID.randomUUID(),
                        "learnerUserId",
                        SECOND,
                        "tutorUserId",
                        TUTOR));
        marketplace.consume(record("marketplace.events.v1", id.toString(), event));
        verify(operations)
                .replaceOpportunity(
                        id,
                        OCCURRED,
                        new ProjectionData.Opportunity("CLOSED", null, null, null, null, null, null, null, null, null));

        reset(operations);
        event.put("eventType", "marketplace.offer.created");
        event.put("payload", Map.of("opportunityId", id, "offerId", UUID.randomUUID()));
        marketplace.consume(record("marketplace.events.v1", id.toString(), event));
        verifyNoInteractions(operations);
    }

    @Test
    void invalidMarketplaceEventsCannotChangeOpportunities() throws Exception {
        var marketplace = new MarketplaceNotificationConsumer(json, operations);
        UUID id = UUID.randomUUID();
        var payload = Map.<String, Object>of(
                "opportunityId",
                id,
                "status",
                "OPEN",
                "subjectId",
                MATH,
                "title",
                "Math",
                "teachingMode",
                "ONLINE",
                "createdAt",
                Instant.now());
        var valid = ownerEvent("marketplace-service", "marketplace.opportunity.updated");
        valid.put("payload", payload);
        for (var mutation : List.of(
                Map.<String, Object>of("producer", "review-service"),
                Map.<String, Object>of("eventVersion", 2),
                Map.<String, Object>of("payload", withValue(payload, "status", "MATCHED")),
                Map.<String, Object>of("payload", withValue(payload, "teachingMode", "HYBRID")),
                Map.<String, Object>of("payload", withValue(payload, "opportunityId", SECOND)))) {
            var bad = new HashMap<>(valid);
            bad.putAll(mutation);
            assertThatThrownBy(() -> marketplace.consume(record("marketplace.events.v1", id.toString(), bad)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        verifyNoInteractions(operations);
    }

    private static Map<String, Object> withValue(Map<String, Object> source, String key, Object value) {
        var copy = new HashMap<>(source);
        copy.put(key, value);
        return copy;
    }

    private Map<String, Object> ownerEvent(String producer, String type) {
        var event = event();
        event.put("producer", producer);
        event.put("eventType", type);
        event.put("occurredAt", OCCURRED);
        return event;
    }

    void skipsTutorVerificationDecisionsOwnedByIdentity() throws Exception {
        var event = event();
        event.put("eventType", "profile.tutor.verification.decided");
        new ProfileNotificationConsumer(json, operations).consume(record("profile.events.v1", TUTOR.toString(), event));
        verifyNoInteractions(operations);
    }

    private Map<String, Object> event() {
        return new HashMap<>(Map.of(
                "eventId",
                UUID.randomUUID(),
                "eventVersion",
                1,
                "eventType",
                ProjectionSource.PROFILE.eventType(),
                "occurredAt",
                Instant.now(),
                "producer",
                "profile-service",
                "payload",
                Map.of("id", TUTOR, "revision", 7, "snapshot", profile())));
    }

    private ConsumerRecord<String, String> record(String topic, String key, Object body) throws Exception {
        return new ConsumerRecord<>(topic, 0, 0, key, json.writeValueAsString(body));
    }
}
