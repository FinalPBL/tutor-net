package com.tutornet.review.application.port.in;

import com.tutornet.review.domain.Reputation;
import com.tutornet.review.domain.Review;
import java.util.List;
import java.util.UUID;

public interface ReviewOperations {
    Review create(UUID relationshipId, int rating, String comment);

    Review moderate(UUID reviewId, Review.Status status);

    Review get(UUID reviewId);

    List<Review> list(UUID tutorId, int page, int size);

    ReviewPage listPage(UUID tutorId, int page, int size);

    Reputation reputation(UUID tutorId);
}
