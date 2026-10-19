package com.tutornet.identity.adapter.in.web.auth;

import com.tutornet.identity.application.port.in.AuthOperations;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@ConditionalOnProperty(name = "identity.auth.enabled", havingValue = "true")
public class AuthenticationController {
    private final AuthOperations auth;

    public AuthenticationController(AuthOperations auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthOperations.Registration register(@Valid @RequestBody Credentials r) {
        return auth.register(r.email(), r.password());
    }

    @PostMapping("/login")
    public AuthOperations.Tokens login(@Valid @RequestBody Credentials r) {
        return auth.login(r.email(), r.password());
    }

    @PostMapping({"/refresh", "/token/refresh"})
    public AuthOperations.Tokens refresh(@Valid @RequestBody Refresh r) {
        return auth.refresh(r.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody Refresh r) {
        auth.logout(r.refreshToken());
    }

    @PostMapping({"/verification/request", "/email-verifications/resend"})
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestVerification(@Valid @RequestBody Email r) {
        auth.requestVerification(r.email());
    }

    @PostMapping({"/verification/confirm", "/email-verifications/confirm"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verify(@Valid @RequestBody Token r) {
        auth.verify(r.token());
    }

    @PostMapping({"/password/reset/request", "/password-reset-requests"})
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestReset(@Valid @RequestBody Email r) {
        auth.requestReset(r.email());
    }

    @PostMapping({"/password/reset/confirm", "/password-resets/confirm"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody Reset r) {
        auth.reset(r.token(), r.password());
    }

    @GetMapping("/me")
    public AuthOperations.UserView me(@AuthenticationPrincipal Jwt jwt) {
        return auth.me(UUID.fromString(jwt.getSubject()));
    }

    public record Credentials(
            @NotBlank @Size(max = 320) String email,
            @NotBlank @Size(max = 256) String password) {
        @Override
        public String toString() {
            return "Credentials[REDACTED]";
        }
    }

    public record Email(@NotBlank @Size(max = 320) String email) {
        @Override
        public String toString() {
            return "Email[REDACTED]";
        }
    }

    public record Refresh(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String refreshToken) {
        @Override
        public String toString() {
            return "Refresh[REDACTED]";
        }
    }

    public record Token(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token) {
        @Override
        public String toString() {
            return "Token[REDACTED]";
        }
    }

    public record Reset(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String token,
            @NotBlank @Size(max = 256) String password) {
        @Override
        public String toString() {
            return "Reset[REDACTED]";
        }
    }
}
