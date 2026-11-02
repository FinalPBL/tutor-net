package com.tutornet.socialcontent.adapter.out.persistence;

import com.tutornet.socialcontent.application.port.out.SocialContentRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSocialContentRepository implements SocialContentRepository {
    private final JdbcTemplate jdbc;

    public JdbcSocialContentRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Post> findPost(UUID id, boolean includeHidden) {
        return jdbc.query("""
                SELECT p.*, (SELECT count(*) FROM post_likes l WHERE l.post_id=p.id) like_count,
                       (SELECT count(*) FROM comments c WHERE c.post_id=p.id AND c.status='ACTIVE') comment_count
                FROM posts p WHERE p.id=? AND (? OR p.status='ACTIVE')
                """, POST, id, includeHidden).stream().findFirst();
    }

    @Override
    public List<Post> listPosts(int limit, int offset) {
        return jdbc.query("""
                SELECT p.*, (SELECT count(*) FROM post_likes l WHERE l.post_id=p.id) like_count,
                       (SELECT count(*) FROM comments c WHERE c.post_id=p.id AND c.status='ACTIVE') comment_count
                FROM posts p WHERE p.status='ACTIVE' ORDER BY p.created_at DESC, p.id DESC LIMIT ? OFFSET ?
                """, POST, limit, offset);
    }

    @Override
    public Post savePost(Post p) {
        jdbc.update(
                """
                INSERT INTO posts(id,author_user_id,content,image_object_key,status,created_at,updated_at)
                VALUES (?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET content=excluded.content,
                image_object_key=excluded.image_object_key,status=excluded.status,updated_at=excluded.updated_at
                """,
                p.id(),
                p.authorId(),
                p.content(),
                p.imageObjectKey(),
                p.status(),
                Timestamp.from(p.createdAt()),
                Timestamp.from(p.updatedAt()));
        return findPost(p.id(), true).orElseThrow();
    }

    @Override
    public void deletePost(UUID id) {
        jdbc.update("DELETE FROM posts WHERE id=?", id);
    }

    @Override
    public Optional<Comment> findComment(UUID id, boolean includeHidden) {
        return jdbc
                .query("SELECT * FROM comments WHERE id=? AND (? OR status='ACTIVE')", COMMENT, id, includeHidden)
                .stream()
                .findFirst();
    }

    @Override
    public List<Comment> listComments(UUID postId, int limit, int offset) {
        return jdbc.query(
                "SELECT * FROM comments WHERE post_id=? AND status='ACTIVE' ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",
                COMMENT,
                postId,
                limit,
                offset);
    }

    @Override
    public Comment saveComment(Comment c) {
        jdbc.update(
                """
                INSERT INTO comments(id,post_id,author_user_id,content,status,created_at,updated_at)
                VALUES (?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET content=excluded.content,status=excluded.status,updated_at=excluded.updated_at
                """,
                c.id(),
                c.postId(),
                c.authorId(),
                c.content(),
                c.status(),
                Timestamp.from(c.createdAt()),
                Timestamp.from(c.updatedAt()));
        return findComment(c.id(), true).orElseThrow();
    }

    @Override
    public void deleteComment(UUID id) {
        jdbc.update("DELETE FROM comments WHERE id=?", id);
    }

    @Override
    public Boolean toggleLike(UUID postId, UUID userId, Instant now) {
        List<String> status =
                jdbc.query("SELECT status FROM posts WHERE id=? FOR UPDATE", (rs, n) -> rs.getString(1), postId);
        if (status.isEmpty()) return null;
        if (!"ACTIVE".equals(status.getFirst())) return null;
        int deleted = jdbc.update("DELETE FROM post_likes WHERE post_id=? AND user_id=?", postId, userId);
        if (deleted > 0) return false;
        jdbc.update(
                "INSERT INTO post_likes(post_id,user_id,created_at) VALUES(?,?,?) ON CONFLICT DO NOTHING",
                postId,
                userId,
                Timestamp.from(now));
        return true;
    }

    private static final RowMapper<Post> POST = (rs, n) -> new Post(
            uuid(rs, "id"),
            uuid(rs, "author_user_id"),
            rs.getString("content"),
            rs.getString("image_object_key"),
            rs.getString("status"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant(),
            rs.getLong("like_count"),
            rs.getLong("comment_count"));
    private static final RowMapper<Comment> COMMENT = (rs, n) -> new Comment(
            uuid(rs, "id"),
            uuid(rs, "post_id"),
            uuid(rs, "author_user_id"),
            rs.getString("content"),
            rs.getString("status"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());

    private static UUID uuid(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, UUID.class);
    }
}
