package com.tutornet.identity.adapter.in.web.auth;

import com.tutornet.identity.platform.security.RestSecurityErrorWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * Per-instance, bounded fixed windows keyed on the remote address. Forwarding headers are only honoured
 * from trusted (internal) proxies via {@code server.forward-headers-strategy: native}.
 */
public final class AuthenticationRateLimitFilter extends OncePerRequestFilter {
    private static final UrlPathHelper PATHS = new UrlPathHelper();
    private final Clock clock;
    private final RestSecurityErrorWriter errors;
    private final int attempts, mailAttempts, maxClients, totalAttempts;
    private final Map<String, Integer> counters = new HashMap<>();
    private long window = Long.MIN_VALUE;
    private int total;

    public AuthenticationRateLimitFilter(
            Clock clock,
            RestSecurityErrorWriter errors,
            int attempts,
            int mailAttempts,
            int maxClients,
            int totalAttempts) {
        if (attempts < 1 || mailAttempts < 1 || maxClients < 1 || totalAttempts < 1)
            throw new IllegalArgumentException("Identity rate limits must be positive");
        this.clock = clock;
        this.errors = errors;
        this.attempts = attempts;
        this.mailAttempts = mailAttempts;
        this.maxClients = maxClients;
        this.totalAttempts = totalAttempts;
    }

    private String scope(String path) {
        return switch (path) {
            case "/api/v1/auth/register",
                    "/api/v1/auth/verification/request",
                    "/api/v1/auth/email-verifications/resend" -> "register";
            case "/api/v1/auth/login", "/api/v1/auth/google" -> "login";
            case "/api/v1/auth/password/reset/request", "/api/v1/auth/password-reset-requests" -> "reset";
            case "/api/v1/auth/registrations/complete",
                    "/api/v1/auth/password/reset/confirm",
                    "/api/v1/auth/password-resets/confirm",
                    "/api/v1/auth/verification/confirm",
                    "/api/v1/auth/email-verifications/confirm" -> "confirm";
            default -> null;
        };
    }

    private synchronized boolean acquire(String key, int limit, long minute) {
        if (minute != window) {
            counters.clear();
            total = 0;
            window = minute;
        }
        if (total >= totalAttempts) return false;
        Integer count = counters.get(key);
        if (count == null && counters.size() >= maxClients) return false;
        int used = count == null ? 0 : count;
        if (used >= limit) return false;
        // Only admitted requests consume the shared budget; a rejected client must not exhaust it for others.
        total++;
        counters.put(key, used + 1);
        return true;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // Decoded like MVC/security matching so percent-encoded paths cannot skip the limit.
        String path = PATHS.getPathWithinApplication(request);
        String scope = scope(path);
        long second = clock.instant().getEpochSecond();
        if ("POST".equals(request.getMethod())
                && scope != null
                && !acquire(
                        scope + ":" + request.getRemoteAddr(),
                        scope.equals("login") || scope.equals("confirm") ? attempts : mailAttempts,
                        Math.floorDiv(second, 60))) {
            response.setHeader("Retry-After", Long.toString(60 - Math.floorMod(second, 60)));
            errors.write(
                    request,
                    response,
                    HttpStatus.TOO_MANY_REQUESTS,
                    "authentication-rate-limited",
                    "Too many authentication attempts",
                    "AUTH_RATE_LIMITED");
            return;
        }
        chain.doFilter(request, response);
    }
}
