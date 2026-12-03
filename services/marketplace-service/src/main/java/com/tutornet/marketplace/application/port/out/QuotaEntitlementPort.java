package com.tutornet.marketplace.application.port.out;

import java.util.UUID;

public interface QuotaEntitlementPort {
    boolean consume(UUID userId, UUID requestId, String resourceType, UUID resourceId);

    static QuotaEntitlementPort noOp() {
        return (userId, requestId, resourceType, resourceId) -> true;
    }
}
