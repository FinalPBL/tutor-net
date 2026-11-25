package com.tutornet.identity.adapter.in.web.auth;

import com.tutornet.identity.application.port.in.*;
import com.tutornet.identity.application.port.in.AccountOperations.Caller;
import com.tutornet.identity.application.port.in.IdentityLifecycleOperations.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnProperty(name = "identity.auth.enabled", havingValue = "true")
public class IdentityLifecycleController {
    private final IdentityLifecycleOperations operations;

    private final GoogleAuthenticationOperations google;

    public IdentityLifecycleController(IdentityLifecycleOperations operations, GoogleAuthenticationOperations google) {
        this.google = google;
        this.operations = operations;
    }

    private Caller caller(Jwt jwt) {
        return new Caller(
                UUID.fromString(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString("sid")),
                ((Number) jwt.getClaim("auth_version")).longValue());
    }

    @GetMapping("/api/v1/usernames/{username}/availability")
    public Availability availability(@PathVariable String username) {
        return operations.availability(username);
    }

    @PutMapping("/api/v1/users/me/username")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void username(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UsernameChange r) {
        operations.username(caller(jwt), r.username(), r.currentPassword());
    }

    @PostMapping("/api/v1/users/me/email-change-requests")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void requestEmail(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody EmailChange r) {
        operations.requestEmail(caller(jwt), r.email(), r.currentPassword());
    }

    @PostMapping("/api/v1/users/me/email-change-requests/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resendEmail(@AuthenticationPrincipal Jwt jwt) {
        operations.resendEmail(caller(jwt));
    }

    @PostMapping("/api/v1/users/me/email-changes/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmEmail(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AuthenticationController.Token r) {
        operations.confirmEmail(caller(jwt), r.token());
    }

    @GetMapping("/api/v1/users/me/auth-accounts")
    public List<LoginAccount> accounts(@AuthenticationPrincipal Jwt jwt) {
        return operations.accounts(caller(jwt));
    }

    @PostMapping("/api/v1/auth/google")
    public AuthOperations.Tokens google(@Valid @RequestBody GoogleToken r) {
        return google.login(r.idToken());
    }

    @PostMapping("/api/v1/users/me/auth-accounts/google")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void link(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GoogleLink r) {
        google.link(caller(jwt), r.idToken(), r.currentPassword());
    }

    @DeleteMapping("/api/v1/users/me/auth-accounts/google")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AccountController.PasswordProof r) {
        operations.unlinkGoogle(caller(jwt), r.currentPassword());
    }

    public record UsernameChange(
            @NotBlank @Size(max = 32) String username,
            @NotBlank @Size(max = 256) String currentPassword) {
        @Override
        public String toString() {
            return "UsernameChange[REDACTED]";
        }
    }

    public record EmailChange(
            @NotBlank @Size(max = 320) String email,
            @NotBlank @Size(max = 256) String currentPassword) {
        @Override
        public String toString() {
            return "EmailChange[REDACTED]";
        }
    }

    public record GoogleToken(@NotBlank @Size(max = 8192) String idToken) {
        @Override
        public String toString() {
            return "GoogleToken[REDACTED]";
        }
    }

    public record GoogleLink(
            @NotBlank @Size(max = 8192) String idToken,
            @NotBlank @Size(max = 256) String currentPassword) {
        @Override
        public String toString() {
            return "GoogleLink[REDACTED]";
        }
    }
}
