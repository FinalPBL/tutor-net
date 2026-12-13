package com.tutornet.review.application.port.in;

import com.tutornet.review.domain.Review;
import java.util.List;

public record ReviewPage(List<Review> items, int page, int size, boolean hasNext) {
    public ReviewPage {
        items = List.copyOf(items);
    }
}
