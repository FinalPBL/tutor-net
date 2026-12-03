package com.tutornet.marketplace.adapter.out.http;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import com.tutornet.marketplace.platform.configuration.SubscriptionClientProperties;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class SubscriptionQuotaClientTest {
    @Test
    void forwardsApprovedServiceBearerToAuthenticatedSubscriptionMeEndpoint() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        SubscriptionQuotaClient client = new SubscriptionQuotaClient(
                builder, new SubscriptionClientProperties("http://subscription.test", "approved-jwt"));

        server.expect(requestTo("http://subscription.test/api/v1/subscriptions/me/quota-consumptions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer approved-jwt"))
                .andRespond(withStatus(HttpStatus.CREATED));

        client.consume(UUID.randomUUID(), UUID.randomUUID(), "MARKETPLACE_REQUEST", UUID.randomUUID());
        server.verify();
    }
}
