package com.tutornet.review.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Reputation(UUID tutorUserId, BigDecimal averageRating, int reviewCount, Instant updatedAt) {}
