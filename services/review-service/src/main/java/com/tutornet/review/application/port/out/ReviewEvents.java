package com.tutornet.review.application.port.out;

import com.tutornet.review.domain.Reputation;
import com.tutornet.review.domain.Review;

public interface ReviewEvents {
    void created(Review review, Reputation reputation);

    void moderated(Review review);
}
