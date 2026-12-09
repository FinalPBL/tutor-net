package com.tutornet.identity.adapter.in.web.auth;

import com.tutornet.identity.application.port.in.*;
import com.tutornet.identity.application.port.in.AccountOperations.*;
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
public class AccountController {
    private final AccountOperations accounts;
    private final AuthOperations auth;

    public AccountController(AccountOperations accounts, AuthOperations auth) {
        this.accounts = accounts;
        this.auth = auth;
    }

    private Caller caller(Jwt jwt) {
        return new Caller(
                UUID.fromString(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString("sid")),
                ((Number) jwt.getClaim("auth_version")).longValue());
    }

    @GetMapping("/api/v1/users/me")
    public AuthOperations.UserView me(@AuthenticationPrincipal Jwt jwt) {
        return auth.me(UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/api/v1/users/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasswordChange r) {
        accounts.changePassword(caller(jwt), r.currentPassword(), r.newPassword());
    }

    @GetMapping("/api/v1/users/me/sessions")
    public List<SessionView> sessions(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return accounts.sessions(caller(jwt), page, size);
    }

    @DeleteMapping("/api/v1/users/me/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        accounts.revokeSession(caller(jwt), sessionId);
    }

    @DeleteMapping("/api/v1/users/me/sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeAll(@AuthenticationPrincipal Jwt jwt) {
        accounts.revokeAll(caller(jwt));
    }

    @GetMapping("/api/v1/admin/users")
    public UserPage users(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String email,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return accounts.users(caller(jwt), email, page, size);
    }

    @GetMapping("/api/v1/admin/users/{userId}")
    public UserDetails user(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        return accounts.user(caller(jwt), userId);
    }

    @PostMapping("/api/v1/admin/users/{userId}/lock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void lock(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, @Valid @RequestBody Reason r) {
        accounts.setLocked(caller(jwt), userId, true, r.reason());
    }

    @PostMapping("/api/v1/admin/users/{userId}/unlock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlock(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, @Valid @RequestBody Reason r) {
        accounts.setLocked(caller(jwt), userId, false, r.reason());
    }

    @DeleteMapping("/api/v1/admin/users/{userId}/sessions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeUser(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, @Valid @RequestBody Reason r) {
        accounts.revokeUserSessions(caller(jwt), userId, r.reason());
    }

    @GetMapping("/api/v1/admin/roles")
    public List<RoleView> roles(@AuthenticationPrincipal Jwt jwt) {
        return accounts.roles(caller(jwt));
    }

    @GetMapping("/api/v1/admin/users/{userId}/roles")
    public List<String> userRoles(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        return accounts.userRoles(caller(jwt), userId);
    }

    @PutMapping("/api/v1/admin/users/{userId}/roles/{roleCode}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void grant(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @PathVariable String roleCode,
            @Valid @RequestBody Reason r) {
        accounts.assignRole(caller(jwt), userId, roleCode, true, r.reason());
    }

    @DeleteMapping("/api/v1/admin/users/{userId}/roles/{roleCode}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @PathVariable String roleCode,
            @Valid @RequestBody Reason r) {
        accounts.assignRole(caller(jwt), userId, roleCode, false, r.reason());
    }

    public record PasswordChange(
            @NotBlank @Size(max = 256) String currentPassword,
            @NotBlank @Size(max = 256) String newPassword) {
        @Override
        public String toString() {
            return "PasswordChange[REDACTED]";
        }
    }

    public record Reason(@NotBlank @Size(max = 500) String reason) {}

    @GetMapping("/api/v1/users/me/sessions/{sessionId}")
    public SessionView session(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        return accounts.session(caller(jwt), sessionId);
    }

    @DeleteMapping("/api/v1/users/me/sessions/others")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeOthers(@AuthenticationPrincipal Jwt jwt) {
        accounts.revokeOthers(caller(jwt));
    }

    @GetMapping("/api/v1/admin/users/{userId}/sessions")
    public List<SessionView> userSessions(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return accounts.userSessions(caller(jwt), userId, page, size);
    }

    @DeleteMapping("/api/v1/admin/users/{userId}/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeUserSession(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID userId,
            @PathVariable UUID sessionId,
            @Valid @RequestBody Reason r) {
        accounts.revokeUserSession(caller(jwt), userId, sessionId, r.reason());
    }

    @PostMapping("/api/v1/users/me/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disableSelf(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PasswordProof r) {
        accounts.disableSelf(caller(jwt), r.currentPassword());
    }

    @PostMapping("/api/v1/admin/users/{userId}/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disable(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, @Valid @RequestBody Reason r) {
        accounts.setDisabled(caller(jwt), userId, true, r.reason());
    }

    @PostMapping("/api/v1/admin/users/{userId}/enable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void enable(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, @Valid @RequestBody Reason r) {
        accounts.setDisabled(caller(jwt), userId, false, r.reason());
    }

    @GetMapping("/api/v1/admin/roles/{roleCode}")
    public RoleView role(@AuthenticationPrincipal Jwt jwt, @PathVariable String roleCode) {
        return accounts.role(caller(jwt), roleCode);
    }

    @GetMapping("/api/v1/admin/permissions")
    public List<PermissionView> permissions(@AuthenticationPrincipal Jwt jwt) {
        return accounts.permissions(caller(jwt));
    }

    @GetMapping("/api/v1/admin/roles/{roleCode}/permissions")
    public List<PermissionView> rolePermissions(@AuthenticationPrincipal Jwt jwt, @PathVariable String roleCode) {
        return accounts.rolePermissions(caller(jwt), roleCode);
    }

    @PutMapping("/api/v1/admin/roles/{roleCode}/permissions/{permissionCode}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void grantPermission(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String roleCode,
            @PathVariable String permissionCode,
            @Valid @RequestBody Reason r) {
        accounts.assignPermission(caller(jwt), roleCode, permissionCode, true, r.reason());
    }

    @DeleteMapping("/api/v1/admin/roles/{roleCode}/permissions/{permissionCode}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokePermission(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String roleCode,
            @PathVariable String permissionCode,
            @Valid @RequestBody Reason r) {
        accounts.assignPermission(caller(jwt), roleCode, permissionCode, false, r.reason());
    }

    public record PasswordProof(@NotBlank @Size(max = 256) String currentPassword) {
        @Override
        public String toString() {
            return "PasswordProof[REDACTED]";
        }
    }
}
