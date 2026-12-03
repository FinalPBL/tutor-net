package com.tutornet.marketplace.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * What a learner fills in when posting a tutoring request. Construction checks what every stored request
 * satisfies; {@link #requireSubmittable()} adds the rules for what a learner submits now.
 */
public record OpportunityDetails(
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
        Set<TimePreference> timePreferences) {

    public enum TeachingMode {
        ONLINE,
        OFFLINE,
        /** Online and offline. The same name Profile, Search and the frontend contract use. */
        BOTH
    }

    public enum FeeUnit {
        HOUR,
        SESSION,
        MONTH
    }

    /** Upper bounds; the frontend form uses a smaller limit (500) for description. */
    public static final int DESCRIPTION_MAX = 2000;

    public static final int TUTOR_REQUIREMENTS_MAX = 1000;

    public OpportunityDetails {
        if (subjectId == null) throw DomainException.invalid("subjectId", "subjectId is required");
        if (gradeId == null) throw DomainException.invalid("gradeId", "gradeId is required");
        if (teachingMode == null) throw DomainException.invalid("teachingMode", "teachingMode is required");
        title = required(title, "title", 255);
        description = optional(description, "description", Integer.MAX_VALUE);
        province = optional(province, "province", 100);
        district = optional(district, "district", 100);
        onlinePlatform = optional(onlinePlatform, "onlinePlatform", 255);
        tutorRequirements = optional(tutorRequirements, "tutorRequirements", Integer.MAX_VALUE);
        if (sessionsPerWeek != null && sessionsPerWeek <= 0) {
            throw DomainException.invalid("sessionsPerWeek", "sessionsPerWeek must be positive");
        }
        if (feeAmount != null) {
            if (feeAmount.signum() < 0) throw DomainException.invalid("feeAmount", "feeAmount must not be negative");
            if (feeAmount.scale() > 2 || feeAmount.precision() - feeAmount.scale() > 10) {
                throw DomainException.invalid("feeAmount", "feeAmount allows 10 digits and 2 decimals");
            }
            if (feeUnit == null) throw DomainException.invalid("feeUnit", "feeUnit is required with feeAmount");
        }
        timePreferences = timePreferences == null ? Set.of() : Set.copyOf(timePreferences);
    }

    /**
     * Rules for a create or update. They are not checked on construction, so requests stored before a rule
     * existed (an OFFLINE request without a province, a longer description) still load and list; the learner
     * has to fix them only when editing.
     */
    public OpportunityDetails requireSubmittable() {
        if (description != null && description.length() > DESCRIPTION_MAX) {
            throw DomainException.invalid(
                    "description", "description must be at most " + DESCRIPTION_MAX + " characters");
        }
        if (tutorRequirements != null && tutorRequirements.length() > TUTOR_REQUIREMENTS_MAX) {
            throw DomainException.invalid(
                    "tutorRequirements", "tutorRequirements must be at most " + TUTOR_REQUIREMENTS_MAX + " characters");
        }
        // An in-person request is useless to tutors without a place. BOTH stays lenient.
        if (teachingMode == TeachingMode.OFFLINE && province == null) {
            throw DomainException.invalid("province", "province is required for OFFLINE teaching");
        }
        return this;
    }

    private static String required(String value, String field, int max) {
        String trimmed = optional(value, field, max);
        if (trimmed == null) throw DomainException.invalid(field, field + " is required");
        return trimmed;
    }

    private static String optional(String value, String field, int max) {
        if (value == null || value.isBlank()) return null;
        String trimmed = value.trim();
        if (trimmed.length() > max) {
            throw DomainException.invalid(field, field + " must be at most " + max + " characters");
        }
        return trimmed;
    }
}
