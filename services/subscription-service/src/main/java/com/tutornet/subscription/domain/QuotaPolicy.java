package com.tutornet.subscription.domain;

import java.util.EnumMap;
import java.util.Map;

public final class QuotaPolicy {
    private final Map<Plan, Integer> limits;

    public QuotaPolicy(Map<Plan, Integer> limits) {
        var copy = new EnumMap<Plan, Integer>(Plan.class);
        copy.putAll(limits);
        if (copy.isEmpty() || copy.values().stream().anyMatch(limit -> limit == null || limit < 0)) {
            throw new IllegalArgumentException("Configured quotas must be non-negative");
        }
        this.limits = Map.copyOf(copy);
    }

    public int limit(Plan plan) {
        var limit = limits.get(plan);
        if (limit == null) throw new IllegalArgumentException("Quota is not configured for plan " + plan);
        return limit;
    }
}
