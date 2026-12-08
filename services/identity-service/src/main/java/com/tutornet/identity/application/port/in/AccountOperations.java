package com.tutornet.identity.application.port.in;

import java.time.Instant;
import java.util.*;

public interface AccountOperations {
    record Caller(UUID userId, UUID sessionId, long authVersion) {}

    record SessionView(UUID sessionId, Instant createdAt, Instant lastUsedAt, Instant expiresAt, boolean current) {}

    record UserDetails(
            UUID userId, String email, String status, boolean emailVerified, List<String> roles, long version) {}

    record UserPage(List<UserDetails> items, int page, int size, long total) {}

    record RoleView(String code, String name) {}

    record PermissionView(String code, String resource, String action, String description) {}

    SessionView session(Caller caller, UUID sessionId);

    void revokeOthers(Caller caller);

    List<SessionView> userSessions(Caller caller, UUID userId, int page, int size);

    void revokeUserSession(Caller caller, UUID userId, UUID sessionId, String reason);

    void disableSelf(Caller caller, String password);

    void setDisabled(Caller caller, UUID userId, boolean disabled, String reason);

    RoleView role(Caller caller, String role);

    List<PermissionView> permissions(Caller caller);

    List<PermissionView> rolePermissions(Caller caller, String role);

    void assignPermission(Caller caller, String role, String permission, boolean assigned, String reason);

    record AccessContext(UUID userId, List<String> roles, boolean accountEnabled, long version) {}

    void changePassword(Caller caller, String currentPassword, String newPassword);

    List<SessionView> sessions(Caller caller, int page, int size);

    void revokeSession(Caller caller, UUID sessionId);

    void revokeAll(Caller caller);

    UserPage users(Caller caller, String email, int page, int size);

    UserDetails user(Caller caller, UUID userId);

    void setLocked(Caller caller, UUID userId, boolean locked, String reason);

    void revokeUserSessions(Caller caller, UUID userId, String reason);

    List<RoleView> roles(Caller caller);

    List<String> userRoles(Caller caller, UUID userId);

    void assignRole(Caller caller, UUID userId, String role, boolean assigned, String reason);

    AccessContext accessContext(UUID userId);

    /** What a Profile tutor-verification decision did to the TUTOR role. */
    enum TutorRoleChange {
        GRANTED,
        REVOKED,
        UNCHANGED,
        UNKNOWN_USER
    }

    /**
     * Applies Profile's tutor verification decision: VERIFIED grants TUTOR, REJECTED revokes it. Granting keeps
     * sessions, so the next token refresh carries the role; revoking ends every session at once.
     */
    TutorRoleChange applyTutorVerification(UUID userId, boolean verified, UUID decidedBy);
}
