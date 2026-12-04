package com.tutornet.socialgraph.application.usecase;

import com.tutornet.socialgraph.application.port.in.SocialGraphQueryPort;
import com.tutornet.socialgraph.application.port.out.SocialGraphRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SocialGraphQueryUseCase implements SocialGraphQueryPort {
    private static final int MAX_PAGE_SIZE = 100;
    private final SocialGraphRepository repository;

    public SocialGraphQueryUseCase(SocialGraphRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserPage followers(UUID actorId, int page, int size) {
        return toPage(repository.findFollowers(actorId, checkedPage(page), checkedSize(size)));
    }

    @Override
    @Transactional(readOnly = true)
    public UserPage following(UUID actorId, int page, int size) {
        return toPage(repository.findFollowing(actorId, checkedPage(page), checkedSize(size)));
    }

    @Override
    @Transactional(readOnly = true)
    public UserPage connections(UUID actorId, int page, int size) {
        return toPage(repository.findConnections(actorId, checkedPage(page), checkedSize(size)));
    }

    private static UserPage toPage(SocialGraphRepository.UserPage page) {
        return new UserPage(page.items(), page.page(), page.size(), page.hasNext());
    }

    private static int checkedPage(int page) {
        if (page < 0) throw new IllegalArgumentException("page must be zero or greater");
        return page;
    }

    private static int checkedSize(int size) {
        if (size < 1 || size > MAX_PAGE_SIZE) throw new IllegalArgumentException("size must be between 1 and 100");
        return size;
    }
}
