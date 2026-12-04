package com.tutornet.socialgraph.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.tutornet.socialgraph.application.port.out.SocialGraphRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SocialGraphQueryUseCaseTest {
    private static final UUID ACTOR = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID FOLLOWER = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID FOLLOWED = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Test
    void returnsAuthenticatedActorFollowingPageWithStablePagination() {
        SocialGraphRepository repository = org.mockito.Mockito.mock(SocialGraphRepository.class);
        when(repository.findFollowing(ACTOR, 0, 2)).thenReturn(new SocialGraphRepository.UserPage(
                List.of(FOLLOWED), 0, 2, true));

        var result = new SocialGraphQueryUseCase(repository).following(ACTOR, 0, 2);

        assertThat(result.items()).containsExactly(FOLLOWED);
        assertThat(result.page()).isZero();
        assertThat(result.size()).isEqualTo(2);
        assertThat(result.hasNext()).isTrue();
    }

    @Test
    void exposesFollowersAndConnectionsThroughTheSameOwnedReadPort() {
        SocialGraphRepository repository = org.mockito.Mockito.mock(SocialGraphRepository.class);
        when(repository.findFollowers(ACTOR, 1, 25)).thenReturn(new SocialGraphRepository.UserPage(
                List.of(FOLLOWER), 1, 25, false));
        when(repository.findConnections(ACTOR, 1, 25)).thenReturn(new SocialGraphRepository.UserPage(
                List.of(FOLLOWED), 1, 25, false));

        var query = new SocialGraphQueryUseCase(repository);

        assertThat(query.followers(ACTOR, 1, 25).items()).containsExactly(FOLLOWER);
        assertThat(query.connections(ACTOR, 1, 25).items()).containsExactly(FOLLOWED);
    }

    @Test
    void rejectsUnboundedOrNegativePagination() {
        SocialGraphRepository repository = org.mockito.Mockito.mock(SocialGraphRepository.class);
        var query = new SocialGraphQueryUseCase(repository);

        assertThatThrownBy(() -> query.following(ACTOR, -1, 20))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> query.following(ACTOR, 0, 101))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
