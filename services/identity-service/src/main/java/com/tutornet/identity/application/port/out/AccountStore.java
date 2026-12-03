package com.tutornet.identity.application.port.out;

import com.tutornet.identity.application.port.in.AccountOperations.*;
import java.time.Instant;
import java.util.*;

public interface AccountStore {
    void lockAdministration();

    Optional<UserDetails> user(UUID id);

    UserPage users(String email, int page, int size);

    List<SessionView> sessions(UUID user, UUID current, Instant now);

    boolean ownsSession(UUID user, UUID session);

    void revokeAll(UUID user);

    void revokeOthers(UUID user, UUID current);

    boolean hasPermission(UUID user, String permission);

    List<PermissionView> permissions();

    List<PermissionView> rolePermissions(String role);

    void setPermission(String role, String permission, boolean assigned, Instant now);

    List<UUID> roleUsers(String role);

    List<RoleView> roles();

    long activeAdmins();

    void setStatus(UUID user, String status, Instant now);

    void setRole(UUID user, String role, boolean assigned, Instant now);

    void invalidate(UUID user, Instant now);

    /**
     * Moves only the user's row version, which is the access-context version Profile compares. Unlike
     * {@link #invalidate} it keeps every session and action token, so it is for changes that only add access.
     */
    void bumpVersion(UUID user, Instant now);

    void audit(UUID actor, UUID target, String action, String reason, Instant now);
}
