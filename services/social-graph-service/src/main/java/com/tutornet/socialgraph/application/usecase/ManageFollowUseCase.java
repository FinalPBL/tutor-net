package com.tutornet.socialgraph.application.usecase;

import com.tutornet.socialgraph.application.port.in.FollowServicePort;
import com.tutornet.socialgraph.application.port.out.SocialGraphEventPublisher;
import com.tutornet.socialgraph.application.port.out.SocialGraphRepository;
import com.tutornet.socialgraph.domain.SocialPair;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ManageFollowUseCase implements FollowServicePort {
    private final SocialGraphRepository repository;
    private final SocialGraphEventPublisher events;
    private final Clock clock;

    public ManageFollowUseCase(SocialGraphRepository repository, SocialGraphEventPublisher events, Clock clock) {
        this.repository = repository;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public FollowResult follow(UUID followerUserId, UUID followedUserId) {
        SocialPair pair = SocialPair.between(followerUserId, followedUserId);
        repository.lockPair(pair);

        var now = clock.instant();
        if (!repository.addFollow(followerUserId, followedUserId, now)) {
            return new FollowResult(false, repository.existsConnection(pair));
        }

        events.followCreated(followerUserId, followedUserId, now);
        if (repository.existsFollow(followedUserId, followerUserId) && repository.addConnection(pair, now)) {
            events.connectionCreated(pair.userAId(), pair.userBId(), now);
            return new FollowResult(true, true);
        }
        return new FollowResult(true, repository.existsConnection(pair));
    }

    @Override
    @Transactional
    public FollowResult unfollow(UUID followerUserId, UUID followedUserId) {
        SocialPair pair = SocialPair.between(followerUserId, followedUserId);
        repository.lockPair(pair);

        var now = clock.instant();
        if (!repository.removeFollow(followerUserId, followedUserId)) {
            return new FollowResult(false, repository.existsConnection(pair));
        }

        events.followRemoved(followerUserId, followedUserId, now);
        if (repository.removeConnection(pair)) {
            events.connectionRemoved(pair.userAId(), pair.userBId(), now);
        }
        return new FollowResult(true, false);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isConnected(UUID firstUserId, UUID secondUserId) {
        if (firstUserId.equals(secondUserId)) return false;
        return repository.existsConnection(SocialPair.between(firstUserId, secondUserId));
    }
}
