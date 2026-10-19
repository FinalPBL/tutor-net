package com.tutornet.identity.application.port.in;

import java.time.Instant;
import java.util.*;

public interface AccountOperations {
    record Caller(UUID userId, UUID sessionId, int authVersion) {}

    record SessionView(UUID sessionId, Instant createdAt, Instant lastUsedAt, Instant expiresAt, boolean current) {}

    record UserDetails(
            UUID userId, String email, String status, boolean emailVerified, List<String> roles, long version) {}

    record UserPage(List<UserDetails> items, int page, int size, long total) {}

    record RoleView(String code, String name) {}

    record AccessContext(UUID userId, List<String> roles, boolean accountEnabled, long version) {}

    void changePassword(Caller caller, String currentPassword, String newPassword);

    List<SessionView> sessions(Caller caller);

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
}
