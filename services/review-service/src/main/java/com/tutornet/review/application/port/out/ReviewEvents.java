package com.tutornet.review.application.port.out;

import com.tutornet.review.domain.Reputation;
import com.tutornet.review.domain.Review;
import java.util.UUID;

public interface ReviewEvents {
    void created(Review review, Reputation reputation);

    void moderated(Review review);

    void reputationSnapshot(UUID tutorUserId, Reputation reputation, long revision);
}
