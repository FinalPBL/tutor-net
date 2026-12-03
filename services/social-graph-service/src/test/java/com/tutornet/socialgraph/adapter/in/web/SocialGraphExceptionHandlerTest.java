package com.tutornet.socialgraph.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.socialgraph.domain.SelfFollowException;
import com.tutornet.socialgraph.platform.web.error.ApiProblemFactory;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class SocialGraphExceptionHandlerTest {
    @Test
    void mapsSelfFollowToBadRequestProblemDetail() {
        var handler = new SocialGraphExceptionHandler(new ApiProblemFactory());
        var response = handler.selfFollow(new SelfFollowException(), new MockHttpServletRequest());

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getProperties()).containsEntry("code", "SELF_FOLLOW_NOT_ALLOWED");
    }
}
