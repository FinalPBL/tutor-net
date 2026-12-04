package com.tutornet.aimatching.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AiMatchingTechnicalConfigurationTest {
    @Test
    void exposesJackson2MapperForLegacyPlatformConsumers() {
        assertThat(new AiMatchingTechnicalConfiguration().legacyPlatformMapper())
                .isInstanceOf(com.fasterxml.jackson.databind.ObjectMapper.class);
    }
}
