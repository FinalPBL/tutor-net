package com.tutornet.aimatching.adapter.out.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.tutornet.aimatching.application.port.out.QuestionConstraintParser.Status;
import com.tutornet.aimatching.domain.DeliveryMode;
import com.tutornet.aimatching.domain.MatchingCriteria;
import com.tutornet.aimatching.infrastructure.AssistantProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class LocalQwenQuestionConstraintParserTest {
    private static final MatchingCriteria CRITERIA =
            new MatchingCriteria("private-subject-id", "private-grade-id", DeliveryMode.BOTH);
    private final RestClient.Builder client = RestClient.builder();
    private final MockRestServiceServer server =
            MockRestServiceServer.bindTo(client).build();

    @Test
    void configuredLocalParserSendsQuestionAndOnlyOwnerModeAndNeedsNoExternalEgress() {
        var parser =
                new LocalQwenQuestionConstraintParser(new AssistantProperties("", true, false, 44123), client.build());
        server.expect(requestTo("http://127.0.0.1:44123/parse"))
                .andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
                .andExpect(headerDoesNotExist(HttpHeaders.COOKIE))
                .andExpect(content()
                        .json("{\"question\":\"prefer online\",\"opportunityMode\":\"BOTH\"}", JsonCompareMode.STRICT))
                .andRespond(withSuccess(
                        "{\"deliveryMode\":\"ONLINE\",\"opportunityMode\":\"BOTH\"}", MediaType.APPLICATION_JSON));

        var parsed = parser.parse("prefer online", CRITERIA, false);
        assertThat(parsed.status()).isEqualTo(Status.PARSED);
        assertThat(parsed.requestedDeliveryMode()).contains("ONLINE");
        assertThat(parsed.requiresExternalProvider()).isFalse();
        server.verify();
    }

    @Test
    void disabledParserNeverInvokesConfiguredWorker() {
        var parser =
                new LocalQwenQuestionConstraintParser(new AssistantProperties("", false, false, 44123), client.build());
        assertThat(parser.parse("prefer online", CRITERIA, false).status()).isEqualTo(Status.PARSER_DISABLED);
        server.verify();
    }

    @Test
    void invalidWorkerOutputRequiresClarification() {
        var parser =
                new LocalQwenQuestionConstraintParser(new AssistantProperties("", true, false, 44123), client.build());
        server.expect(requestTo("http://127.0.0.1:44123/parse"))
                .andRespond(withSuccess(
                        "{\"deliveryMode\":\"ONLINE\",\"opportunityMode\":\"BOTH\"} {}", MediaType.APPLICATION_JSON));
        assertThat(parser.parse("prefer online", CRITERIA, false).status()).isEqualTo(Status.UNSUPPORTED);
        server.verify();
    }

    @Test
    void mismatchedOwnerEvidenceOrIncompatibleModeRequiresClarification() {
        var parser =
                new LocalQwenQuestionConstraintParser(new AssistantProperties("", true, false, 44123), client.build());
        var online = new MatchingCriteria("private-subject-id", "private-grade-id", DeliveryMode.ONLINE);
        server.expect(requestTo("http://127.0.0.1:44123/parse"))
                .andRespond(withSuccess(
                        "{\"deliveryMode\":\"ONLINE\",\"opportunityMode\":\"BOTH\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://127.0.0.1:44123/parse"))
                .andRespond(withSuccess(
                        "{\"deliveryMode\":\"OFFLINE\",\"opportunityMode\":\"ONLINE\"}", MediaType.APPLICATION_JSON));
        assertThat(parser.parse("prefer online", online, false).status()).isEqualTo(Status.UNSUPPORTED);
        assertThat(parser.parse("prefer offline", online, false).status()).isEqualTo(Status.UNSUPPORTED);
        server.verify();
    }

    @Test
    void busyWorkerRejectsAnotherRequestAndAllowsTheNextAfterCompletion() {
        var parser =
                new LocalQwenQuestionConstraintParser(new AssistantProperties("", true, false, 44123), client.build());
        server.expect(requestTo("http://127.0.0.1:44123/parse")).andRespond(request -> {
            assertThat(parser.parse("prefer offline", CRITERIA, false).unsupportedConstraintCodes())
                    .containsExactly("LOCAL_QWEN_PARSER_UNAVAILABLE");
            return withSuccess("{\"deliveryMode\":\"ONLINE\",\"opportunityMode\":\"BOTH\"}", MediaType.APPLICATION_JSON)
                    .createResponse(request);
        });
        server.expect(requestTo("http://127.0.0.1:44123/parse"))
                .andRespond(withSuccess(
                        "{\"deliveryMode\":\"OFFLINE\",\"opportunityMode\":\"BOTH\"}", MediaType.APPLICATION_JSON));
        assertThat(parser.parse("prefer online", CRITERIA, false).requestedDeliveryMode())
                .contains("ONLINE");
        assertThat(parser.parse("prefer offline", CRITERIA, false).requestedDeliveryMode())
                .contains("OFFLINE");
        server.verify();
    }
}
