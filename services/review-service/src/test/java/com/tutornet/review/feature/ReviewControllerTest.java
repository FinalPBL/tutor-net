package com.tutornet.review.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tutornet.review.adapter.in.web.ReviewController;
import com.tutornet.review.application.port.in.ReviewOperations;
import com.tutornet.review.application.port.in.ReviewPage;
import com.tutornet.review.domain.Review;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReviewControllerTest {
    @Test
    void listKeepsArrayBodyAndExposesContinuationHeaders() {
        ReviewOperations operations = mock(ReviewOperations.class);
        ReviewController controller = new ReviewController(operations);
        UUID tutorId = UUID.randomUUID();
        var review = new Review(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                tutorId,
                5,
                null,
                Review.Status.VISIBLE,
                Instant.EPOCH,
                Instant.EPOCH);
        when(operations.listPage(tutorId, 1, 2)).thenReturn(new ReviewPage(List.of(review), 1, 2, true));

        var response = controller.list(tutorId, 1, 2);

        assertThat(response.getBody()).containsExactly(review);
        assertThat(response.getHeaders().getFirst("X-Page")).isEqualTo("1");
        assertThat(response.getHeaders().getFirst("X-Size")).isEqualTo("2");
        assertThat(response.getHeaders().getFirst("X-Has-Next")).isEqualTo("true");
    }
}
