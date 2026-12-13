package com.tutornet.socialgraph.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.tutornet.socialgraph.application.port.out.SocialGraphProjectionRepository;
import com.tutornet.socialgraph.application.port.out.SocialGraphRepository;
import com.tutornet.socialgraph.application.port.out.SocialGraphRepository.ProjectionState;
import com.tutornet.socialgraph.domain.SocialPair;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ApplySocialGraphProjectionUseCaseTest {
    private static final UUID USER_A = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID USER_B = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Mock
    private SocialGraphProjectionRepository projection;

    @Mock
    private SocialGraphRepository relationships;

    @ParameterizedTest
    @CsvSource({"created, true", "created, false", "deleted, false", "deleted, true"})
    void reconcilesFollowEventWithAuthoritativeDirection(String change, boolean exists) {
        var useCase = new ApplySocialGraphProjectionUseCase(projection, relationships);
        when(relationships.followProjectionState(USER_B, USER_A)).thenReturn(new ProjectionState(exists, 7));

        useCase.apply(EVENT_ID, "social-graph.follow." + change + ".v1", USER_B, USER_A);

        var calls = inOrder(relationships, projection);
        calls.verify(relationships).followProjectionState(USER_B, USER_A);
        calls.verify(projection).applyFollow(USER_B, USER_A, exists, 7);
        verifyNoMoreInteractions(relationships, projection);
    }

    @ParameterizedTest
    @CsvSource({"created, true", "created, false", "deleted, false", "deleted, true"})
    void reconcilesConnectionEventWithAuthoritativePair(String change, boolean exists) {
        var useCase = new ApplySocialGraphProjectionUseCase(projection, relationships);
        var pair = SocialPair.between(USER_A, USER_B);
        when(relationships.connectionProjectionState(pair)).thenReturn(new ProjectionState(exists, 7));

        useCase.apply(EVENT_ID, "social-graph.connection." + change + ".v1", USER_A, USER_B);

        var calls = inOrder(relationships, projection);
        calls.verify(relationships).connectionProjectionState(pair);
        calls.verify(projection).applyConnection(USER_A, USER_B, exists, 7);
        verifyNoMoreInteractions(relationships, projection);
    }

    @Test
    void rejectsUnknownEventTypes() {
        var useCase = new ApplySocialGraphProjectionUseCase(projection, relationships);

        assertThatThrownBy(() -> useCase.apply(EVENT_ID, "Unknown", USER_A, USER_B))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(relationships, projection);
    }
}
