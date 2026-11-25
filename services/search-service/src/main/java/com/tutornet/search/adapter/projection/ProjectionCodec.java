package com.tutornet.search.adapter.projection;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.domain.*;
import java.util.UUID;

public class ProjectionCodec {
    private final ObjectMapper json;

    public ProjectionCodec(ObjectMapper json) {
        this.json = json;
    }

    public ProjectionChange decode(ProjectionSource source, JsonNode payload) {
        try {
            if (!payload.isObject()
                    || payload.size() != 3
                    || !payload.path("revision").isIntegralNumber()
                    || !payload.path("revision").canConvertToLong()
                    || !payload.path("id").isTextual()
                    || !payload.path("snapshot").isObject())
                throw new IllegalArgumentException("Invalid projection payload");
            Class<? extends ProjectionData> type =
                    switch (source) {
                        case PROFILE -> ProjectionData.Profile.class;
                        case SKILLS -> ProjectionData.Skills.class;
                        case AVAILABILITY -> ProjectionData.Availability.class;
                        case REPUTATION -> ProjectionData.Reputation.class;
                        case OPPORTUNITY -> ProjectionData.Opportunity.class;
                    };
            JsonNode snapshot = payload.path("snapshot");
            if (source == ProjectionSource.PROFILE && !snapshot.path("visible").isBoolean())
                throw new IllegalArgumentException("visible is required");
            if (source == ProjectionSource.REPUTATION
                    && (!snapshot.path("reviewCount").isIntegralNumber()
                            || !snapshot.path("reviewCount").canConvertToLong()))
                throw new IllegalArgumentException("reviewCount required");
            ProjectionData data = json.readerFor(type)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(snapshot);
            return new ProjectionChange(
                    UUID.fromString(payload.path("id").asText()),
                    source,
                    payload.path("revision").asLong(),
                    data);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid " + source + " projection payload", e);
        }
    }
}
