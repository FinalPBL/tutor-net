package com.tutornet.review.application.port.out;

import com.tutornet.review.domain.Reputation;
import com.tutornet.review.domain.Review;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReviewStore {
    Reputation insertAndSummarize(Review review);

    Optional<Review> find(UUID id);

    Optional<Review> lock(UUID id);

    void setStatus(Review review);

    List<Review> list(UUID tutorId, int page, int size);

    List<Review> listPage(UUID tutorId, int page, int size);

    Optional<Reputation> reputation(UUID tutorId);

    default long advanceReputationRevision(UUID tutorId) {
        return 1L;
    }
}
