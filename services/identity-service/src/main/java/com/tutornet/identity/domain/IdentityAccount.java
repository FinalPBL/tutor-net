package com.tutornet.identity.domain;

import java.util.List;
import java.util.UUID;

public record IdentityAccount(
        UUID userId,
        UUID accountId,
        String email,
        String passwordHash,
        boolean verified,
        String status,
        long authVersion,
        List<String> roles) {
    public IdentityAccount {
        roles = List.copyOf(roles);
    }

    public boolean active() {
        return "ACTIVE".equals(status);
    }

    @Override
    public String toString() {
        return "IdentityAccount[" + userId + "]";
    }
}
