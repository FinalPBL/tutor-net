package com.tutornet.socialcontent.adapter.out.persistence;

import com.tutornet.socialcontent.application.port.out.SocialContentStore;
import com.tutornet.socialcontent.domain.SocialContent.Comment;
import com.tutornet.socialcontent.domain.SocialContent.Post;
import com.tutornet.socialcontent.domain.SocialContent.Status;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSocialContentStore implements SocialContentStore {
    private final JdbcTemplate jdbc;

    public JdbcSocialContentStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void recordModeration(UUID actorId, String targetType, UUID targetId, String action, Instant occurredAt) {
        jdbc.update(
                "INSERT INTO moderation_audit(actor_user_id, target_type, target_id, action, occurred_at) VALUES (?, ?, ?, ?, ?)",
                actorId,
                targetType,
                targetId,
                action,
                java.sql.Timestamp.from(occurredAt));
    }

    @Override
    public void lockPost(UUID postId) {
        jdbc.query("SELECT id FROM posts WHERE id = ? FOR UPDATE", (rs, row) -> rs.getObject(1), postId);
    }

    @Override
    public void lockComment(UUID commentId) {
        jdbc.query("SELECT id FROM comments WHERE id = ? FOR UPDATE", (rs, row) -> rs.getObject(1), commentId);
    }

    @Override
    public Optional<Post> findPost(UUID postId, UUID actorId, boolean includeHidden) {
        String sql = """
                SELECT p.id, p.author_user_id, p.content, p.image_object_key, p.status, p.created_at, p.updated_at,
                       (SELECT count(*) FROM post_likes l WHERE l.post_id = p.id) AS like_count,
                       (SELECT count(*) FROM comments c WHERE c.post_id = p.id AND c.status = 'ACTIVE') AS comment_count,
                       CASE WHEN CAST(? AS UUID) IS NULL THEN false ELSE EXISTS
                            (SELECT 1 FROM post_likes l WHERE l.post_id = p.id AND l.user_id = ?) END AS liked
                FROM posts p WHERE p.id = ? AND (? OR p.status = 'ACTIVE')
                """;
        return jdbc.query(sql, POST_MAPPER, actorId, actorId, postId, includeHidden).stream()
                .findFirst();
    }

    @Override
    public Page<Post> findPosts(UUID actorId, int page, int size, boolean includeHidden) {
        long total = jdbc.queryForObject(
                "SELECT count(*) FROM posts WHERE (? OR status = 'ACTIVE')", Long.class, includeHidden);
        String sql = """
                SELECT p.id, p.author_user_id, p.content, p.image_object_key, p.status, p.created_at, p.updated_at,
                       (SELECT count(*) FROM post_likes l WHERE l.post_id = p.id) AS like_count,
                       (SELECT count(*) FROM comments c WHERE c.post_id = p.id AND c.status = 'ACTIVE') AS comment_count,
                       CASE WHEN CAST(? AS UUID) IS NULL THEN false ELSE EXISTS
                            (SELECT 1 FROM post_likes l WHERE l.post_id = p.id AND l.user_id = ?) END AS liked
                FROM posts p WHERE (? OR p.status = 'ACTIVE')
                ORDER BY p.created_at DESC, p.id DESC LIMIT ? OFFSET ?
                """;
        List<Post> items = jdbc.query(sql, POST_MAPPER, actorId, actorId, includeHidden, size, (long) page * size);
        return new Page<>(items, page, size, total);
    }

    @Override
    public Post savePost(Post post) {
        jdbc.update(
                """
                        INSERT INTO posts(id, author_user_id, content, image_object_key, status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (id) DO UPDATE SET content = EXCLUDED.content,
                          image_object_key = EXCLUDED.image_object_key, status = EXCLUDED.status, updated_at = EXCLUDED.updated_at
                        """,
                post.id(),
                post.authorUserId(),
                post.content(),
                post.imageObjectKey(),
                post.status().name(),
                java.sql.Timestamp.from(post.createdAt()),
                java.sql.Timestamp.from(post.updatedAt()));
        return post;
    }

    @Override
    public boolean deletePost(UUID postId) {
        return jdbc.update("DELETE FROM posts WHERE id = ?", postId) == 1;
    }

    private static final String COMMENT_SELECT = """
            SELECT c.*, (SELECT count(*) FROM comment_likes l WHERE l.comment_id = c.id) AS like_count,
              EXISTS (SELECT 1 FROM comment_likes l WHERE l.comment_id = c.id AND l.user_id = ?) AS liked
            FROM comments c
            """;

    @Override
    public Optional<Comment> findComment(UUID commentId, UUID actorId) {
        return jdbc.query(COMMENT_SELECT + " WHERE c.id = ?", COMMENT_MAPPER, actorId, commentId).stream()
                .findFirst();
    }

    @Override
    public Page<Comment> findComments(UUID postId, UUID actorId, int page, int size, boolean includeHidden) {
        long total = jdbc.queryForObject(
                "SELECT count(*) FROM comments WHERE post_id = ? AND (? OR status = 'ACTIVE')",
                Long.class,
                postId,
                includeHidden);
        List<Comment> items = jdbc.query(
                COMMENT_SELECT + """
                     WHERE c.post_id = ? AND (? OR c.status = 'ACTIVE')
                     ORDER BY c.created_at DESC, c.id DESC LIMIT ? OFFSET ?
                    """, COMMENT_MAPPER, actorId, postId, includeHidden, size, (long) page * size);
        return new Page<>(items, page, size, total);
    }

    @Override
    public Comment saveComment(Comment comment) {
        jdbc.update(
                """
                        INSERT INTO comments(id, post_id, author_user_id, content, status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (id) DO UPDATE SET content = EXCLUDED.content,
                          status = EXCLUDED.status, updated_at = EXCLUDED.updated_at
                        """,
                comment.id(),
                comment.postId(),
                comment.authorUserId(),
                comment.content(),
                comment.status().name(),
                java.sql.Timestamp.from(comment.createdAt()),
                java.sql.Timestamp.from(comment.updatedAt()));
        return comment;
    }

    @Override
    public void requireActivePost(UUID postId) {
        List<Boolean> active = jdbc.query(
                "SELECT status = 'ACTIVE' FROM posts WHERE id = ? FOR UPDATE", (rs, row) -> rs.getBoolean(1), postId);
        if (active.isEmpty())
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Post not found");
        if (!active.getFirst())
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "A hidden post cannot receive comments");
    }

    @Override
    public boolean deleteComment(UUID commentId) {
        return jdbc.update("DELETE FROM comments WHERE id = ?", commentId) == 1;
    }

    @Override
    public void setCommentLike(UUID commentId, UUID userId, boolean liked, Instant createdAt) {
        if (liked) {
            jdbc.update(
                    "INSERT INTO comment_likes(comment_id,user_id,created_at) VALUES (?,?,?) ON CONFLICT DO NOTHING",
                    commentId,
                    userId,
                    java.sql.Timestamp.from(createdAt));
        } else {
            jdbc.update("DELETE FROM comment_likes WHERE comment_id = ? AND user_id = ?", commentId, userId);
        }
    }

    @Override
    public boolean toggleLike(UUID postId, UUID userId, Instant createdAt) {
        List<Boolean> state = jdbc.query(
                "SELECT status = 'ACTIVE' FROM posts WHERE id = ? FOR UPDATE", (rs, row) -> rs.getBoolean(1), postId);
        if (state.isEmpty())
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND, "Post not found");
        if (!state.getFirst())
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT, "A hidden post cannot receive likes");
        int removed = jdbc.update("DELETE FROM post_likes WHERE post_id = ? AND user_id = ?", postId, userId);
        if (removed > 0) return false;
        return jdbc.update(
                        "INSERT INTO post_likes(post_id, user_id, created_at) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                        postId,
                        userId,
                        java.sql.Timestamp.from(createdAt))
                == 1;
    }

    @Override
    public void setLike(UUID postId, UUID userId, boolean liked, Instant createdAt) {
        requireActivePost(postId);
        if (liked)
            jdbc.update(
                    "INSERT INTO post_likes(post_id,user_id,created_at) VALUES (?,?,?) ON CONFLICT DO NOTHING",
                    postId,
                    userId,
                    java.sql.Timestamp.from(createdAt));
        else jdbc.update("DELETE FROM post_likes WHERE post_id = ? AND user_id = ?", postId, userId);
    }

    @Override
    public long countLikes(UUID postId) {
        return jdbc.queryForObject("SELECT count(*) FROM post_likes WHERE post_id = ?", Long.class, postId);
    }

    @Override
    public void deleteLikesByUser(UUID userId) {
        jdbc.update("DELETE FROM post_likes WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM comment_likes WHERE user_id = ?", userId);
    }

    private static final RowMapper<Post> POST_MAPPER = (rs, row) -> new Post(
            rs.getObject("id", UUID.class),
            rs.getObject("author_user_id", UUID.class),
            rs.getString("content"),
            rs.getString("image_object_key"),
            Status.valueOf(rs.getString("status")),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant(),
            rs.getLong("like_count"),
            rs.getLong("comment_count"),
            rs.getBoolean("liked"));

    private static final RowMapper<Comment> COMMENT_MAPPER = JdbcSocialContentStore::mapComment;

    private static Comment mapComment(ResultSet rs, int row) throws SQLException {
        return new Comment(
                rs.getObject("id", UUID.class),
                rs.getObject("post_id", UUID.class),
                rs.getObject("author_user_id", UUID.class),
                rs.getString("content"),
                Status.valueOf(rs.getString("status")),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("like_count"),
                rs.getBoolean("liked"));
    }
}
