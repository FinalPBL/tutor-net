package com.tutornet.search.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record SearchCriteria(
        List<UUID> subjectIds,
        List<UUID> gradeIds,
        List<UUID> areaIds,
        String mode,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        String currency,
        String billingUnit,
        Instant availableFrom,
        Instant availableTo,
        BigDecimal minRating,
        String sort,
        int page,
        int size) {
    public SearchCriteria {
        subjectIds = ids(subjectIds);
        gradeIds = ids(gradeIds);
        areaIds = ids(areaIds);
        if (mode != null && !Set.of("ONLINE", "OFFLINE").contains(mode))
            throw new IllegalArgumentException("Invalid mode");
        if (page < 0 || size < 1 || size > 100 || (long) page * size + size > 10_000)
            throw new IllegalArgumentException("Invalid page/size or result window exceeded");
        sort = sort == null ? "id" : sort;
        if (!Set.of("id", "price_asc", "price_desc", "rating_desc", "newest").contains(sort))
            throw new IllegalArgumentException("Unsupported sort");
        boolean hasPrice = minPrice != null || maxPrice != null || sort.startsWith("price_");
        if (hasPrice && (currency == null || billingUnit == null))
            throw new IllegalArgumentException("Price requires currency and billingUnit");
        if ((currency == null) != (billingUnit == null))
            throw new IllegalArgumentException("Currency and billingUnit are a pair");
        if (currency != null) {
            Currency.getInstance(currency);
            if (!Set.of("HOUR", "SESSION", "MONTH").contains(billingUnit))
                throw new IllegalArgumentException("Invalid billing unit");
        }
        for (BigDecimal value : new BigDecimal[] {minPrice, maxPrice}) {
            if (value != null
                    && (value.signum() < 0
                            || value.scale() > 2
                            || value.precision() > 14
                            || value.precision() - value.scale() > 12))
                throw new IllegalArgumentException("Invalid price");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0)
            throw new IllegalArgumentException("minPrice exceeds maxPrice");
        if ((availableFrom == null) != (availableTo == null)
                || (availableFrom != null && !availableFrom.isBefore(availableTo)))
            throw new IllegalArgumentException("Valid availableFrom/availableTo interval required");
        if (minRating != null
                && (minRating.compareTo(BigDecimal.ONE) < 0 || minRating.compareTo(BigDecimal.valueOf(5)) > 0))
            throw new IllegalArgumentException("minRating must be between 1 and 5");
    }

    public void validateFor(IndexType type) {
        if (type == IndexType.TUTORS && sort.equals("newest"))
            throw new IllegalArgumentException("newest is an Opportunity sort");
        if (type == IndexType.OPPORTUNITIES
                && (minRating != null || sort.equals("rating_desc") || sort.startsWith("price_")))
            throw new IllegalArgumentException("Unsupported Opportunity rating/price sort");
    }

    private static List<UUID> ids(List<UUID> ids) {
        if (ids == null) return List.of();
        if (ids.size() > 50) throw new IllegalArgumentException("Maximum 50 IDs per filter");
        return List.copyOf(ids);
    }
}
