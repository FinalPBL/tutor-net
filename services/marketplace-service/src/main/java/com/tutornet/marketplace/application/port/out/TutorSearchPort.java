package com.tutornet.marketplace.application.port.out;

import com.fasterxml.jackson.databind.JsonNode;

public interface TutorSearchPort {
    JsonNode search(JsonNode opportunity, String bearerToken);
}
