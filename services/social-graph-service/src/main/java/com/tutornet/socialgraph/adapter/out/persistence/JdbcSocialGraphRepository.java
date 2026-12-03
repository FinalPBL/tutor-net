package com.tutornet.socialgraph.adapter.out.persistence;

import com.tutornet.socialgraph.application.port.out.SocialGraphRepository;
import com.tutornet.socialgraph.domain.SocialPair;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSocialGraphRepository implements SocialGraphRepository {
    private final JdbcTemplate jdbc;

    public JdbcSocialGraphRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void lockPair(SocialPair pair) {
        jdbc.query(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))",
                (ResultSetExtractor<Void>) rs -> null,
                pair.lockKey());
    }

    @Override
    public boolean addFollow(UUID followerUserId, UUID followedUserId, Instant createdAt) {
        return jdbc.update(
                        "INSERT INTO follows (follower_user_id, followed_user_id, created_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                        followerUserId,
                        followedUserId,
                        Timestamp.from(createdAt))
                == 1;
    }

    @Override
    public boolean removeFollow(UUID followerUserId, UUID followedUserId) {
        return jdbc.update(
                        "DELETE FROM follows WHERE follower_user_id = ? AND followed_user_id = ?",
                        followerUserId,
                        followedUserId)
                == 1;
    }

    @Override
    public boolean existsFollow(UUID followerUserId, UUID followedUserId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM follows WHERE follower_user_id = ? AND followed_user_id = ?)",
                Boolean.class,
                followerUserId,
                followedUserId);
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public boolean addConnection(SocialPair pair, Instant createdAt) {
        return jdbc.update(
                        "INSERT INTO connections (user_a_id, user_b_id, created_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                        pair.userAId(),
                        pair.userBId(),
                        Timestamp.from(createdAt))
                == 1;
    }

    @Override
    public boolean removeConnection(SocialPair pair) {
        return jdbc.update(
                        "DELETE FROM connections WHERE user_a_id = ? AND user_b_id = ?", pair.userAId(), pair.userBId())
                == 1;
    }

    @Override
    public boolean existsConnection(SocialPair pair) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM connections WHERE user_a_id = ? AND user_b_id = ?)",
                Boolean.class,
                pair.userAId(),
                pair.userBId());
        return Boolean.TRUE.equals(exists);
    }
}
