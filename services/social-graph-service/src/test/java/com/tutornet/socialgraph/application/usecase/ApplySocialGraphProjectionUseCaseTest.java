package com.tutornet.socialgraph.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

import com.tutornet.socialgraph.application.port.out.SocialGraphProjectionRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ApplySocialGraphProjectionUseCaseTest {
    private static final UUID USER_A = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID USER_B = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Mock
    private SocialGraphProjectionRepository projection;

    @Test
    void dispatchesFollowEventsToProjection() {
        var useCase = new ApplySocialGraphProjectionUseCase(projection);

        useCase.apply(EVENT_ID, "social-graph.follow.created.v1", USER_A, USER_B);
        useCase.apply(EVENT_ID, "social-graph.follow.deleted.v1", USER_A, USER_B);

        verify(projection).applyFollow(USER_A, USER_B, true);
        verify(projection).applyFollow(USER_A, USER_B, false);
    }

    @Test
    void dispatchesConnectionEventsToProjection() {
        var useCase = new ApplySocialGraphProjectionUseCase(projection);

        useCase.apply(EVENT_ID, "social-graph.connection.created.v1", USER_A, USER_B);
        useCase.apply(EVENT_ID, "social-graph.connection.deleted.v1", USER_A, USER_B);

        verify(projection).applyConnection(USER_A, USER_B, true);
        verify(projection).applyConnection(USER_A, USER_B, false);
    }

    @Test
    void rejectsUnknownEventTypes() {
        var useCase = new ApplySocialGraphProjectionUseCase(projection);

        assertThatThrownBy(() -> useCase.apply(EVENT_ID, "Unknown", USER_A, USER_B))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
