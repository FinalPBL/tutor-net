package com.tutornet.socialgraph.adapter.out.persistence;

import com.tutornet.socialgraph.application.port.out.SocialGraphRepository;
import com.tutornet.socialgraph.domain.SocialPair;
import java.sql.Timestamp;
import java.util.List;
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
        boolean changed = jdbc.update(
                        "INSERT INTO follows (follower_user_id, followed_user_id, created_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                        followerUserId,
                        followedUserId,
                        Timestamp.from(createdAt))
                == 1;
        if (changed) {
            advanceRevision("FOLLOW", followerUserId, followedUserId, true);
        }
        return changed;
    }

    @Override
    public boolean removeFollow(UUID followerUserId, UUID followedUserId) {
        boolean changed = jdbc.update(
                        "DELETE FROM follows WHERE follower_user_id = ? AND followed_user_id = ?",
                        followerUserId,
                        followedUserId)
                == 1;
        if (changed) {
            advanceRevision("FOLLOW", followerUserId, followedUserId, false);
        }
        return changed;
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
    public ProjectionState followProjectionState(UUID followerUserId, UUID followedUserId) {
        return jdbc.queryForObject(
                """
                SELECT COALESCE(r.revision, 0) AS revision,
                       f.follower_user_id IS NOT NULL AS edge_exists
                FROM (SELECT ?::uuid AS user_a_id, ?::uuid AS user_b_id) requested
                LEFT JOIN social_graph_edge_revision r
                  ON r.edge_type = 'FOLLOW'
                 AND r.user_a_id = requested.user_a_id
                 AND r.user_b_id = requested.user_b_id
                LEFT JOIN follows f
                  ON f.follower_user_id = requested.user_a_id
                 AND f.followed_user_id = requested.user_b_id
                """,
                (rs, rowNum) -> new ProjectionState(rs.getBoolean("edge_exists"), rs.getLong("revision")),
                followerUserId,
                followedUserId);
    }

    @Override
    public boolean addConnection(SocialPair pair, Instant createdAt) {
        boolean changed = jdbc.update(
                        "INSERT INTO connections (user_a_id, user_b_id, created_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                        pair.userAId(),
                        pair.userBId(),
                        Timestamp.from(createdAt))
                == 1;
        if (changed) {
            advanceRevision("CONNECTION", pair.userAId(), pair.userBId(), true);
        }
        return changed;
    }

    @Override
    public boolean removeConnection(SocialPair pair) {
        boolean changed = jdbc.update(
                        "DELETE FROM connections WHERE user_a_id = ? AND user_b_id = ?",
                        pair.userAId(),
                        pair.userBId())
                == 1;
        if (changed) {
            advanceRevision("CONNECTION", pair.userAId(), pair.userBId(), false);
        }
        return changed;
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

    @Override
    public ProjectionState connectionProjectionState(SocialPair pair) {
        return jdbc.queryForObject(
                """
                SELECT COALESCE(r.revision, 0) AS revision,
                       c.user_a_id IS NOT NULL AS edge_exists
                FROM (SELECT ?::uuid AS user_a_id, ?::uuid AS user_b_id) requested
                LEFT JOIN social_graph_edge_revision r
                  ON r.edge_type = 'CONNECTION'
                 AND r.user_a_id = requested.user_a_id
                 AND r.user_b_id = requested.user_b_id
                LEFT JOIN connections c
                  ON c.user_a_id = requested.user_a_id
                 AND c.user_b_id = requested.user_b_id
                """,
                (rs, rowNum) -> new ProjectionState(rs.getBoolean("edge_exists"), rs.getLong("revision")),
                pair.userAId(),
                pair.userBId());
    }

    @Override
    public UserPage findFollowers(UUID userId, int page, int size) {
        return page(
                "SELECT follower_user_id FROM follows WHERE followed_user_id = ? ORDER BY created_at DESC, follower_user_id LIMIT ? OFFSET ?",
                userId,
                page,
                size);
    }

    @Override
    public UserPage findFollowing(UUID userId, int page, int size) {
        return page(
                "SELECT followed_user_id FROM follows WHERE follower_user_id = ? ORDER BY created_at DESC, followed_user_id LIMIT ? OFFSET ?",
                userId,
                page,
                size);
    }

    @Override
    public UserPage findConnections(UUID userId, int page, int size) {
        return page(
                "SELECT CASE WHEN user_a_id = ? THEN user_b_id ELSE user_a_id END "
                        + "FROM connections WHERE user_a_id = ? OR user_b_id = ? "
                        + "ORDER BY created_at DESC, CASE WHEN user_a_id = ? THEN user_b_id ELSE user_a_id END LIMIT ? OFFSET ?",
                userId,
                userId,
                userId,
                userId,
                page,
                size);
    }

    private UserPage page(String sql, UUID userId, int page, int size) {
        long offset = Math.multiplyExact((long) page, size);
        List<UUID> items = jdbc.query(
                sql,
                (rs, rowNum) -> rs.getObject(1, UUID.class),
                userId,
                size + 1,
                offset);
        boolean hasNext = items.size() > size;
        if (hasNext) items = items.subList(0, size);
        return new UserPage(items, page, size, hasNext);
    }

    private UserPage page(String sql, UUID first, UUID second, UUID third, UUID fourth, int page, int size) {
        long offset = Math.multiplyExact((long) page, size);
        List<UUID> items = jdbc.query(
                sql,
                (rs, rowNum) -> rs.getObject(1, UUID.class),
                first,
                second,
                third,
                fourth,
                size + 1,
                offset);
        boolean hasNext = items.size() > size;
        if (hasNext) items = items.subList(0, size);
        return new UserPage(items, page, size, hasNext);
    }

    private void advanceRevision(String edgeType, UUID userAId, UUID userBId, boolean exists) {
        jdbc.update(
                """
                INSERT INTO social_graph_edge_revision (edge_type, user_a_id, user_b_id, revision, edge_exists)
                VALUES (?, ?, ?, 1, ?)
                ON CONFLICT (edge_type, user_a_id, user_b_id)
                DO UPDATE SET revision = social_graph_edge_revision.revision + 1,
                              edge_exists = EXCLUDED.edge_exists
                """,
                edgeType,
                userAId,
                userBId,
                exists);
    }
}
