package com.tutornet.messaging.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.messaging.domain.DomainException;
import com.tutornet.messaging.platform.web.error.ApiProblemFactory;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

class MessagingExceptionHandlerTest {

    @Test
    void exposesMissingResourcesUsingThePublicProblemCode() {
        var request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/conversations/missing");
        var response = new MessagingExceptionHandler(new ApiProblemFactory())
                .domain(DomainException.notFound("Conversation not found"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody().getProperties()).containsEntry("code", "RESOURCE_NOT_FOUND");
        assertThat(response.getBody().getType().toString()).isEqualTo("urn:company:problem:resource-not-found");
    }
}
