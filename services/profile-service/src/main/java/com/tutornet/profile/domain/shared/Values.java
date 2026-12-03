package com.tutornet.profile.domain.shared;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class Values {
    private Values() {}

    public static String text(String v, String field, int max, boolean required) {
        if (v == null) {
            if (required) throw DomainException.invalid(field, "Required");
            return null;
        }
        v = v.strip();
        if (v.isBlank() || v.codePointCount(0, v.length()) > max)
            throw DomainException.invalid(field, "Blank or too long");
        return v;
    }

    public record FullName(String value) {
        public FullName {
            value = text(value, "fullName", 150, true);
        }
    }

    public record ExperienceYears(Integer value) {
        public ExperienceYears {
            if (value != null && value < 0)
                throw DomainException.invalid("experienceYears", "Must be an integer >= 0 or null");
        }
    }

    public record YearRange(Integer start, Integer end) {
        public YearRange {
            if (start != null && (start < 1 || start > 9999))
                throw DomainException.invalid("startYear", "Year must be 1..9999 or null");
            if (end != null && (end < 1 || end > 9999))
                throw DomainException.invalid("endYear", "Year must be 1..9999 or null");
            if (start != null && end != null && start > end)
                throw DomainException.invalid("endYear", "End must not precede start");
        }
    }

    public record DateRange(LocalDate start, LocalDate end) {
        public DateRange {
            if (start != null && end != null && start.isAfter(end))
                throw DomainException.invalid("endDate", "End must not precede start");
        }
    }

    public record VndAmount(BigDecimal value) {
        public VndAmount {
            if (value == null) throw DomainException.invalid("amount", "Positive decimal required");
            if (value.signum() <= 0 || value.scale() > 2 || value.compareTo(new BigDecimal("9999999999.99")) > 0)
                throw DomainException.invalid("amount", "Use a positive VND amount with at most 2 decimal places");
        }
    }

    public record ObjectKey(String value) {
        public ObjectKey {
            value = text(value, "objectKey", 512, true);
        }
    }

    public enum TeachingMode {
        ONLINE,
        OFFLINE,
        BOTH
    }

    public enum BillingUnit {
        HOUR,
        SESSION,
        MONTH
    }

    public enum VerificationStatus {
        DRAFT,
        PENDING,
        VERIFIED,
        REJECTED;

        public VerificationStatus decide(VerificationStatus decision) {
            if (this != PENDING) throw DomainException.state("Only PENDING records can be decided");
            if (decision != VERIFIED && decision != REJECTED)
                throw DomainException.invalid("status", "Use VERIFIED, REJECTED");
            return decision;
        }

        public VerificationStatus resubmit() {
            if (this != REJECTED) throw DomainException.state("Only REJECTED records can be resubmitted");
            return PENDING;
        }
    }
}
