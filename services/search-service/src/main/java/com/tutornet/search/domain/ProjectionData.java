package com.tutornet.search.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Search-owned public fragments, not entities imported from another service. */
public sealed interface ProjectionData {
    /** Matches Marketplace's own opportunity title limit, so every owner-accepted title can be indexed. */
    int TITLE_MAX = 255;
    /** Search's published bio limit; longer owner bios are shortened, not rejected. */
    int BIO_MAX = 2000;

    record Rate(BigDecimal amount, String currency, String billingUnit) {
        public Rate {
            if (amount == null
                    || amount.signum() < 0
                    || amount.scale() > 2
                    || amount.precision() > 14
                    || amount.precision() - amount.scale() > 12)
                throw new IllegalArgumentException("amount must be nonnegative with at most two decimals");
            Currency.getInstance(Objects.requireNonNull(currency, "currency"));
            if (!Set.of("HOUR", "SESSION", "MONTH").contains(billingUnit))
                throw new IllegalArgumentException("Unsupported billing unit");
        }
    }

    record Window(Instant start, Instant end) {
        public Window {
            if (start == null || end == null || !start.isBefore(end))
                throw new IllegalArgumentException("Window start must precede end");
        }
    }

    record Capability(UUID subjectId, List<UUID> gradeIds, List<UUID> skillIds) {
        public Capability {
            Objects.requireNonNull(subjectId, "subjectId");
            gradeIds = bounded(gradeIds);
            skillIds = bounded(skillIds == null ? List.of() : skillIds);
        }
    }

    record Profile(
            boolean visible, String fullName, String bio, List<UUID> areaIds, List<String> modes, List<Rate> rates)
            implements ProjectionData {
        public Profile {
            if (visible) {
                fullName = requiredText(fullName, 150);
                // Profile stores bio unbounded; Search keeps a bounded excerpt instead of rejecting the tutor.
                bio = truncated(bio, BIO_MAX);
                areaIds = bounded(areaIds);
                modes = checkedModes(modes);
                rates = bounded(rates);
            } else {
                fullName = null;
                bio = null;
                areaIds = List.of();
                modes = List.of();
                rates = List.of();
            }
        }
    }

    record Skills(List<Capability> capabilities, List<UUID> skillIds) implements ProjectionData {
        public Skills(List<Capability> capabilities) {
            this(capabilities, List.of());
        }

        public Skills {
            capabilities = bounded(capabilities);
            skillIds = bounded(skillIds == null ? List.of() : skillIds);
        }
    }

    record Availability(List<Window> windows) implements ProjectionData {
        public Availability {
            windows = bounded(windows);
        }
    }

    record Reputation(BigDecimal averageRating, long reviewCount) implements ProjectionData {
        public Reputation {
            if (reviewCount < 0
                    || (reviewCount == 0 && averageRating != null)
                    || (reviewCount > 0
                            && (averageRating == null
                                    || averageRating.compareTo(BigDecimal.ONE) < 0
                                    || averageRating.compareTo(BigDecimal.valueOf(5)) > 0)))
                throw new IllegalArgumentException("Invalid reputation summary");
        }
    }

    record Opportunity(
            String status,
            String title,
            UUID subjectId,
            UUID gradeId,
            List<UUID> areaIds,
            List<String> modes,
            Rate budget,
            List<Window> preferredWindows,
            Instant createdAt,
            Instant expiresAt)
            implements ProjectionData {
        public Opportunity {
            if (!Set.of("OPEN", "CLOSED", "DELETED", "EXPIRED").contains(status))
                throw new IllegalArgumentException("Invalid opportunity status");
            if ("OPEN".equals(status)) {
                title = requiredText(title, TITLE_MAX);
                Objects.requireNonNull(subjectId, "subjectId");
                Objects.requireNonNull(createdAt, "createdAt");
                if (expiresAt != null && !expiresAt.isAfter(createdAt))
                    throw new IllegalArgumentException("expiresAt must follow createdAt");
                areaIds = bounded(areaIds);
                modes = checkedModes(modes);
                preferredWindows = bounded(preferredWindows);
            } else {
                title = null;
                subjectId = null;
                gradeId = null;
                areaIds = List.of();
                modes = List.of();
                budget = null;
                preferredWindows = List.of();
                createdAt = null;
                expiresAt = null;
            }
        }
    }

    private static <T> List<T> bounded(List<T> values) {
        if (values == null || values.size() > 500)
            throw new IllegalArgumentException("Array required; maximum 500 items");
        return List.copyOf(values);
    }

    private static List<String> checkedModes(List<String> modes) {
        var copy = bounded(modes);
        if (!Set.of("ONLINE", "OFFLINE").containsAll(copy)) throw new IllegalArgumentException("Invalid mode");
        return copy;
    }

    private static String requiredText(String text, int max) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("Text is required");
        return optionalText(text, max);
    }

    private static String truncated(String text, int max) {
        if (text == null || text.codePointCount(0, text.length()) <= max) return text;
        return text.substring(0, text.offsetByCodePoints(0, max));
    }

    private static String optionalText(String text, int max) {
        if (text != null && text.codePointCount(0, text.length()) > max)
            throw new IllegalArgumentException("Text too long");
        return text;
    }
}
