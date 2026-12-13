package com.tutornet.marketplace.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import com.tutornet.marketplace.platform.configuration.SubscriptionClientProperties;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class SubscriptionQuotaClientTest {
    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void forwardsValidatedLearnerTokenToSubscription() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SubscriptionQuotaClient client =
                new SubscriptionQuotaClient(builder, new SubscriptionClientProperties("http://subscription.test"));
        SecurityContextHolder.getContext().setAuthentication(authentication("learner-token", "learner"));

        server.expect(requestTo("http://subscription.test/api/v1/subscriptions/me/quota-consumptions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer learner-token"))
                .andRespond(withStatus(HttpStatus.CREATED));

        client.consume(UUID.randomUUID(), UUID.randomUUID(), "MARKETPLACE_REQUEST", UUID.randomUUID());
        server.verify();
    }

    @Test
    void forwardsDifferentValidatedTutorTokenInsteadOfStaticServiceIdentity() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SubscriptionQuotaClient client =
                new SubscriptionQuotaClient(builder, new SubscriptionClientProperties("http://subscription.test"));
        SecurityContextHolder.getContext().setAuthentication(authentication("tutor-token", "tutor"));

        server.expect(requestTo("http://subscription.test/api/v1/subscriptions/me/quota-consumptions"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer tutor-token"))
                .andRespond(withStatus(HttpStatus.CREATED));

        client.consume(UUID.randomUUID(), UUID.randomUUID(), "MARKETPLACE_OFFER", UUID.randomUUID());
        server.verify();
    }

    @Test
    void failsClosedWithoutValidatedBearer() {
        SubscriptionQuotaClient client = new SubscriptionQuotaClient(
                RestClient.builder(), new SubscriptionClientProperties("http://subscription.test"));

        assertThatThrownBy(() ->
                        client.consume(UUID.randomUUID(), UUID.randomUUID(), "MARKETPLACE_REQUEST", UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("validated bearer token");
    }

    private static JwtAuthenticationToken authentication(String token, String subject) {
        Jwt jwt = Jwt.withTokenValue(token)
                .header("alg", "none")
                .claim("sub", subject)
                .build();
        return new JwtAuthenticationToken(jwt);
    }
}
