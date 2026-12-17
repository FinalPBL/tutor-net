package com.tutornet.aimatching.adapter.out.parser;

import com.tutornet.aimatching.application.port.in.AssistantTutorRequest;
import com.tutornet.aimatching.application.port.out.QuestionConstraintParser;
import com.tutornet.aimatching.domain.DeliveryMode;
import com.tutornet.aimatching.domain.MatchingCriteria;
import com.tutornet.aimatching.infrastructure.AssistantProperties;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class LocalQwenQuestionConstraintParser implements QuestionConstraintParser {
    private static final int MAX_RESPONSE_BYTES = 128;
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();
    private final AssistantProperties properties;
    private final DisabledQuestionConstraintParser disabled;
    private final RestClient client;
    private final Semaphore slot = new Semaphore(1);

    @Autowired
    public LocalQwenQuestionConstraintParser(AssistantProperties properties) {
        this(properties, localClient());
    }

    LocalQwenQuestionConstraintParser(AssistantProperties properties, RestClient client) {
        this.properties = properties;
        this.disabled = new DisabledQuestionConstraintParser(properties);
        this.client = client;
    }

    @Override
    public ParsedQuestionConstraints parse(
            String question, MatchingCriteria opportunityCriteria, boolean externalProviderConsent) {
        if (!properties.questionParserEnabled() || properties.localQwenPort() == 0) {
            return disabled.parse(question, opportunityCriteria, externalProviderConsent);
        }
        if (question == null
                || question.isBlank()
                || question.length() > AssistantTutorRequest.MAX_QUESTION_LENGTH
                || opportunityCriteria == null
                || opportunityCriteria.deliveryMode() == null) {
            return ParsedQuestionConstraints.unsupported(List.of("UNSUPPORTED_QUESTION_CONSTRAINTS"));
        }
        if (!slot.tryAcquire()) return unavailable();
        DeliveryMode opportunityMode = opportunityCriteria.deliveryMode();
        try {
            byte[] payload =
                    JSON.writeValueAsBytes(Map.of("question", question, "opportunityMode", opportunityMode.name()));
            return client.post()
                    .uri("http://127.0.0.1:" + properties.localQwenPort() + "/parse")
                    .contentType(MediaType.APPLICATION_JSON)
                    .contentLength(payload.length)
                    .body(payload)
                    .exchange((request, response) -> {
                        if (response.getStatusCode().value() == 422) {
                            return ParsedQuestionConstraints.unsupported(List.of("UNSUPPORTED_QUESTION_CONSTRAINTS"));
                        }
                        if (response.getStatusCode().value() != 200) return unavailable();
                        byte[] body = response.getBody().readNBytes(MAX_RESPONSE_BYTES + 1);
                        if (body.length > MAX_RESPONSE_BYTES) return unavailable();
                        JsonNode result = JSON.readTree(body);
                        if (result == null
                                || !result.isObject()
                                || result.size() != 2
                                || !opportunityMode
                                        .name()
                                        .equals(result.path("opportunityMode").asText(""))) {
                            return unavailable();
                        }
                        String mode = result.path("deliveryMode").asText("");
                        Optional<DeliveryMode> proposed = DeliveryMode.tryParse(mode)
                                .filter(value -> value != DeliveryMode.BOTH && opportunityMode.canNarrowTo(value));
                        if (proposed.isEmpty()) return unavailable();
                        return ParsedQuestionConstraints.parsed(
                                Optional.empty(), Optional.empty(), proposed.map(DeliveryMode::name), List.of(), false);
                    });
        } catch (RuntimeException unavailable) {
            return unavailable();
        } finally {
            slot.release();
        }
    }

    private static ParsedQuestionConstraints unavailable() {
        return ParsedQuestionConstraints.unsupported(List.of("LOCAL_QWEN_PARSER_UNAVAILABLE"));
    }

    private static RestClient localClient() {
        HttpClient client = HttpClient.newBuilder()
                .proxy(HttpClient.Builder.NO_PROXY)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(22));
        return RestClient.builder().requestFactory(factory).build();
    }
}
