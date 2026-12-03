package com.tutornet.socialgraph.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.socialgraph.application.port.out.SocialGraphEventPublisher;
import com.tutornet.socialgraph.application.port.out.SocialGraphRepository;
import com.tutornet.socialgraph.domain.SelfFollowException;
import com.tutornet.socialgraph.domain.SocialPair;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ManageFollowUseCaseTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final Instant NOW = Instant.parse("2026-10-28T00:00:00Z");

    @Mock
    private SocialGraphRepository repository;

    @Mock
    private SocialGraphEventPublisher events;

    private ManageFollowUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new ManageFollowUseCase(repository, events, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void rejectsSelfFollowBeforePersistence() {
        assertThatThrownBy(() -> useCase.follow(ALICE, ALICE)).isInstanceOf(SelfFollowException.class);
        verify(repository, never()).lockPair(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void oneWayFollowCreatesFollowEventButNoConnection() {
        when(repository.addFollow(ALICE, BOB, NOW)).thenReturn(true);
        when(repository.existsFollow(BOB, ALICE)).thenReturn(false);
        when(repository.existsConnection(SocialPair.between(ALICE, BOB))).thenReturn(false);

        var result = useCase.follow(ALICE, BOB);

        assertThat(result)
                .isEqualTo(
                        new com.tutornet.socialgraph.application.port.in.FollowServicePort.FollowResult(true, false));
        verify(repository).lockPair(SocialPair.between(ALICE, BOB));
        verify(events).followCreated(ALICE, BOB, NOW);
        verify(events, never())
                .connectionCreated(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
    }

    @Test
    void reverseFollowCreatesCanonicalConnectionOnce() {
        when(repository.addFollow(BOB, ALICE, NOW)).thenReturn(true);
        when(repository.existsFollow(ALICE, BOB)).thenReturn(true);
        when(repository.addConnection(SocialPair.between(ALICE, BOB), NOW)).thenReturn(true);

        var result = useCase.follow(BOB, ALICE);

        assertThat(result.connected()).isTrue();
        verify(events).followCreated(BOB, ALICE, NOW);
        verify(events).connectionCreated(ALICE, BOB, NOW);
        verify(repository).addConnection(SocialPair.between(ALICE, BOB), NOW);
    }

    @Test
    void repeatedFollowDoesNotPublishEvents() {
        when(repository.addFollow(ALICE, BOB, NOW)).thenReturn(false);
        when(repository.existsConnection(SocialPair.between(ALICE, BOB))).thenReturn(false);

        var result = useCase.follow(ALICE, BOB);

        assertThat(result.changed()).isFalse();
        verify(events, never())
                .followCreated(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
    }

    @Test
    void unfollowRemovesDerivedConnectionAndEmitsBothChanges() {
        when(repository.removeFollow(ALICE, BOB)).thenReturn(true);
        when(repository.removeConnection(SocialPair.between(ALICE, BOB))).thenReturn(true);

        var result = useCase.unfollow(ALICE, BOB);

        assertThat(result)
                .isEqualTo(
                        new com.tutornet.socialgraph.application.port.in.FollowServicePort.FollowResult(true, false));
        verify(repository).lockPair(SocialPair.between(ALICE, BOB));
        verify(events).followRemoved(ALICE, BOB, NOW);
        verify(events).connectionRemoved(ALICE, BOB, NOW);
    }

    @Test
    void repeatedUnfollowDoesNotPublishEvents() {
        when(repository.removeFollow(ALICE, BOB)).thenReturn(false);
        when(repository.existsConnection(SocialPair.between(ALICE, BOB))).thenReturn(false);

        var result = useCase.unfollow(ALICE, BOB);

        assertThat(result.changed()).isFalse();
        verify(events, never())
                .followRemoved(
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
    }
}
