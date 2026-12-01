package com.tutornet.identity.adapter.in.web.auth;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.tutornet.identity.platform.security.RestSecurityErrorWriter;
import com.tutornet.identity.platform.web.error.ApiProblemFactory;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;

class AuthenticationRateLimitFilterTest {
    final Clock clock = org.mockito.Mockito.mock(Clock.class);
    final AuthenticationRateLimitFilter filter = new AuthenticationRateLimitFilter(
            clock,
            new RestSecurityErrorWriter(JsonMapper.builder().findAndAddModules().build(), new ApiProblemFactory(clock)),
            2,
            1,
            2,
            10);

    MockHttpServletResponse post(String path, String remote, String forwarded) throws Exception {
        var request = new MockHttpServletRequest("POST", path);
        request.setRemoteAddr(remote);
        request.addHeader("X-Forwarded-For", forwarded);
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> res.setContentType("passed"));
        return response;
    }

    @Test
    void aliasesShareQuotaForwardingHeadersCannotBypassAndWindowRecovers() throws Exception {
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.ofEpochSecond(125));
        assertThat(post("/api/v1/auth/password/reset/request", "127.0.0.1", "one")
                        .getStatus())
                .isEqualTo(200);
        var denied = post("/api/v1/auth/password-reset-requests", "127.0.0.1", "two");
        assertThat(denied.getStatus()).isEqualTo(429);
        assertThat(denied.getHeader("Retry-After")).isEqualTo("55");
        assertThat(denied.getContentAsString()).contains("AUTH_RATE_LIMITED");
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.ofEpochSecond(180));
        assertThat(post("/api/v1/auth/password-reset-requests", "127.0.0.1", "three")
                        .getStatus())
                .isEqualTo(200);
    }

    @Test
    void rejectedClientCannotExhaustTheSharedQuota() throws Exception {
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.ofEpochSecond(125));
        assertThat(post("/api/v1/auth/login", "a", "a").getStatus()).isEqualTo(200);
        assertThat(post("/api/v1/auth/login", "a", "a").getStatus()).isEqualTo(200);
        for (int i = 0; i < 20; i++)
            assertThat(post("/api/v1/auth/login", "a", "a").getStatus()).isEqualTo(429);
        assertThat(post("/api/v1/auth/login", "b", "b").getStatus()).isEqualTo(200);
    }

    @Test
    void memoryCapacityFailsClosedAndOtherEndpointsAreUnaffected() throws Exception {
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.ofEpochSecond(125));
        post("/api/v1/auth/login", "a", "a");
        post("/api/v1/auth/login", "b", "b");
        assertThat(post("/api/v1/auth/login", "c", "c").getStatus()).isEqualTo(429);
        assertThat(post("/api/v1/auth/refresh", "c", "c").getStatus()).isEqualTo(200);
    }

    @Test
    void percentEncodedPathIsStillRateLimited() throws Exception {
        org.mockito.Mockito.when(clock.instant()).thenReturn(Instant.ofEpochSecond(125));
        assertThat(post("/api/v1/auth/login", "e", "e").getStatus()).isEqualTo(200);
        assertThat(post("/api/v1/auth/login", "e", "e").getStatus()).isEqualTo(200);
        assertThat(post("/api/v1/auth/l%6Fgin", "e", "e").getStatus()).isEqualTo(429);
    }
}
