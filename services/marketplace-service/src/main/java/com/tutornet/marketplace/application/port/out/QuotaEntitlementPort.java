package com.tutornet.marketplace.application.port.out;

import java.util.UUID;

public interface QuotaEntitlementPort {
    boolean consume(UUID userId, UUID requestId, String resourceType, UUID resourceId);

    boolean compensate(UUID userId, UUID requestId, String resourceType, UUID resourceId);

    static QuotaEntitlementPort noOp() {
        return new QuotaEntitlementPort() {
            public boolean consume(UUID userId, UUID requestId, String resourceType, UUID resourceId) {
                return true;
            }

            public boolean compensate(UUID userId, UUID requestId, String resourceType, UUID resourceId) {
                return true;
            }
        };
    }
}
