package com.tutornet.marketplace.adapter.in.web.dto;

import com.tutornet.marketplace.domain.LearningRelationship;
import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.OpportunityDetails.FeeUnit;
import com.tutornet.marketplace.domain.OpportunityDetails.TeachingMode;
import com.tutornet.marketplace.domain.SavedApplicant;
import com.tutornet.marketplace.domain.TimePreference;
import com.tutornet.marketplace.domain.TutorOffer;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Request and response bodies. Field rules live in the domain, so invalid input returns 422. */
public final class MarketplaceDto {

    private MarketplaceDto() {}

    public record TimePreferenceDto(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime) {
        static TimePreferenceDto from(TimePreference p) {
            return new TimePreferenceDto(p.dayOfWeek(), p.startTime(), p.endTime());
        }
    }

    public record CreateOpportunityRequest(
            UUID subjectId,
            UUID gradeId,
            String title,
            String description,
            TeachingMode teachingMode,
            String province,
            String district,
            String onlinePlatform,
            Integer sessionsPerWeek,
            String tutorRequirements,
            BigDecimal feeAmount,
            FeeUnit feeUnit,
            Boolean feeNegotiable,
            LocalDate expectedStartDate,
            List<TimePreferenceDto> timePreferences) {

        public OpportunityDetails toDetails() {
            Set<TimePreference> preferences = timePreferences == null
                    ? Set.of()
                    : timePreferences.stream()
                            .map(p -> new TimePreference(p.dayOfWeek(), p.startTime(), p.endTime()))
                            .collect(Collectors.toSet());
            return new OpportunityDetails(
                    subjectId,
                    gradeId,
                    title,
                    description,
                    teachingMode,
                    province,
                    district,
                    onlinePlatform,
                    sessionsPerWeek,
                    tutorRequirements,
                    feeAmount,
                    feeUnit,
                    Boolean.TRUE.equals(feeNegotiable),
                    expectedStartDate,
                    preferences);
        }
    }

    public record OpportunityResponse(
            UUID id,
            UUID learnerUserId,
            UUID subjectId,
            UUID gradeId,
            String title,
            String description,
            TeachingMode teachingMode,
            String province,
            String district,
            String onlinePlatform,
            Integer sessionsPerWeek,
            String tutorRequirements,
            BigDecimal feeAmount,
            FeeUnit feeUnit,
            boolean feeNegotiable,
            LocalDate expectedStartDate,
            List<TimePreferenceDto> timePreferences,
            TutoringOpportunity.Status status,
            Instant createdAt,
            Instant updatedAt) {

        public static OpportunityResponse from(TutoringOpportunity o) {
            OpportunityDetails d = o.details();
            List<TimePreferenceDto> preferences = d.timePreferences().stream()
                    .sorted(Comparator.comparing(TimePreference::dayOfWeek).thenComparing(TimePreference::startTime))
                    .map(TimePreferenceDto::from)
                    .toList();
            return new OpportunityResponse(
                    o.id(),
                    o.learnerUserId(),
                    d.subjectId(),
                    d.gradeId(),
                    d.title(),
                    d.description(),
                    d.teachingMode(),
                    d.province(),
                    d.district(),
                    d.onlinePlatform(),
                    d.sessionsPerWeek(),
                    d.tutorRequirements(),
                    d.feeAmount(),
                    d.feeUnit(),
                    d.feeNegotiable(),
                    d.expectedStartDate(),
                    preferences,
                    o.status(),
                    o.createdAt(),
                    o.updatedAt());
        }
    }

    public record SubmitOfferRequest(String message) {}

    public record OfferResponse(
            UUID id,
            UUID opportunityId,
            UUID tutorUserId,
            String message,
            TutorOffer.Status status,
            Instant createdAt,
            Instant updatedAt) {

        public static OfferResponse from(TutorOffer o) {
            return new OfferResponse(
                    o.id(), o.opportunityId(), o.tutorUserId(), o.message(), o.status(), o.createdAt(), o.updatedAt());
        }
    }

    public record ApplicantOfferResponse(
            UUID id,
            UUID opportunityId,
            UUID tutorUserId,
            String message,
            TutorOffer.Status status,
            Instant createdAt,
            Instant updatedAt,
            boolean savedByLearner) {

        public static ApplicantOfferResponse from(TutorOffer offer, boolean savedByLearner) {
            return new ApplicantOfferResponse(
                    offer.id(),
                    offer.opportunityId(),
                    offer.tutorUserId(),
                    offer.message(),
                    offer.status(),
                    offer.createdAt(),
                    offer.updatedAt(),
                    savedByLearner);
        }
    }

    public record SavedApplicantResponse(
            UUID offerId,
            UUID opportunityId,
            UUID tutorUserId,
            String message,
            TutorOffer.Status status,
            Instant createdAt,
            Instant updatedAt,
            Instant savedAt) {

        public static SavedApplicantResponse from(SavedApplicant saved) {
            TutorOffer offer = saved.offer();
            return new SavedApplicantResponse(
                    offer.id(),
                    offer.opportunityId(),
                    offer.tutorUserId(),
                    offer.message(),
                    offer.status(),
                    offer.createdAt(),
                    offer.updatedAt(),
                    saved.savedAt());
        }
    }

    public record RelationshipResponse(
            UUID id,
            UUID opportunityId,
            UUID learnerUserId,
            UUID tutorUserId,
            UUID acceptedOfferId,
            Instant createdAt) {

        public static RelationshipResponse from(LearningRelationship r) {
            return new RelationshipResponse(
                    r.id(), r.opportunityId(), r.learnerUserId(), r.tutorUserId(), r.acceptedOfferId(), r.createdAt());
        }
    }

    public record ChatEligibilityResponse(boolean eligible) {}
}
