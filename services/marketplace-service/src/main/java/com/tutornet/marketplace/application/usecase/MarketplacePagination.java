package com.tutornet.marketplace.application.usecase;

import com.tutornet.marketplace.domain.DomainException;

final class MarketplacePagination {
    private MarketplacePagination() {}

    static void validate(int page, int size) {
        if (page < 0 || page > 10_000)
            throw DomainException.invalid("page", "page must be between 0 and 10000");
        if (size < 1 || size > 50)
            throw DomainException.invalid("size", "size must be between 1 and 50");
    }
}
