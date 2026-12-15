package com.tutornet.aimatching.adapter.out.http;

import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import tools.jackson.databind.JsonNode;

final class MarketplaceOpportunityDetail {
    private MarketplaceOpportunityDetail() {}

    static boolean hasObservedUpdatedAt(JsonNode detail) {
        JsonNode updatedAt = detail.path("updatedAt");
        if (!updatedAt.isTextual()) return false;
        try {
            OffsetDateTime.parse(updatedAt.asText());
            return true;
        } catch (DateTimeParseException invalidTimestamp) {
            return false;
        }
    }
}
