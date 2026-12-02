package com.tutornet.feed.adapter.out.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.feed.application.port.in.FeedItemView;
import com.tutornet.feed.application.port.out.FeedProjectionPort;
import com.tutornet.feed.application.port.out.FeedQueryPort;
import com.tutornet.feed.domain.FeedCursor;
import com.tutornet.feed.domain.FeedItemType;
import com.tutornet.feed.domain.FeedProjection;
import com.tutornet.feed.domain.FeedVisibility;
import com.tutornet.feed.platform.id.IdGenerator;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JdbcFeedProjectionAdapter implements FeedProjectionPort, FeedQueryPort {
    private static final TypeReference<LinkedHashMap<String, Object>> PAYLOAD_TYPE = new TypeReference<>() {};

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final IdGenerator ids;
    private final Clock clock;

    public JdbcFeedProjectionAdapter(
            NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper, IdGenerator ids, Clock clock) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.ids = ids;
        this.clock = clock;
    }

    @Override
    public List<FeedItemView> findVisibleItems(UUID viewerUserId, FeedItemType itemType, FeedCursor cursor, int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT item.id, item.item_type, item.source_id, item.author_user_id,
                       item.published_at, item.payload || COALESCE(author.payload, '{}'::jsonb) AS payload,
                       CASE WHEN following.followed_user_id IS NULL THEN 1 ELSE 0 END AS followed_bucket
                FROM feed_items item
                LEFT JOIN feed_following_projection following
                  ON following.follower_user_id = :viewerUserId
                 AND following.followed_user_id = item.author_user_id
                LEFT JOIN feed_author_snapshots author ON author.author_user_id = item.author_user_id
                WHERE item.visibility_status = 'VISIBLE'
                """);
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("viewerUserId", viewerUserId)
                .addValue("limit", limit);
        if (itemType != null) {
            sql.append(" AND item.item_type = :itemType");
            parameters.addValue("itemType", itemType.name());
        }
        if (cursor != null) {
            sql.append("""
                     AND (
                       CASE WHEN following.followed_user_id IS NULL THEN 1 ELSE 0 END > :cursorBucket
                       OR (
                         CASE WHEN following.followed_user_id IS NULL THEN 1 ELSE 0 END = :cursorBucket
                         AND (item.published_at < :cursorPublishedAt
                           OR (item.published_at = :cursorPublishedAt AND item.id < :cursorItemId))
                       )
                     )
                    """);
            parameters.addValue("cursorBucket", cursor.followedBucket());
            parameters.addValue("cursorPublishedAt", Timestamp.from(cursor.publishedAt()));
            parameters.addValue("cursorItemId", cursor.itemId());
        }
        sql.append(" ORDER BY followed_bucket ASC, item.published_at DESC, item.id DESC LIMIT :limit");
        return jdbc.query(sql.toString(), parameters, (rs, rowNum) -> view(rs));
    }

    @Override
    public void upsertItem(FeedProjection projection) {
        Instant now = clock.instant();
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("id", ids.nextId())
                .addValue("itemType", projection.itemType().name())
                .addValue("sourceId", projection.sourceId())
                .addValue("authorUserId", projection.authorUserId())
                .addValue("sourceStatus", projection.sourceStatus())
                .addValue("visibility", projection.visibility().name())
                .addValue("payload", json(projection.payload()))
                .addValue("sourceVersion", projection.sourceVersion())
                .addValue("publishedAt", Timestamp.from(projection.publishedAt()))
                .addValue("sourceUpdatedAt", timestamp(projection.sourceUpdatedAt()))
                .addValue("now", Timestamp.from(now));
        jdbc.update("""
                INSERT INTO feed_items (
                    id, item_type, source_id, author_user_id, source_status, visibility_status,
                    payload, source_version, published_at, source_updated_at, created_at, updated_at
                ) VALUES (
                    :id, :itemType, :sourceId, :authorUserId, :sourceStatus, :visibility,
                    CAST(:payload AS jsonb) || COALESCE((
                        SELECT jsonb_build_object(
                            'authorName', prior.payload -> 'authorName',
                            'authorAvatarUrl', prior.payload -> 'authorAvatarUrl',
                            'authorSnapshotUpdatedAt', prior.payload -> 'authorSnapshotUpdatedAt'
                        )
                        FROM feed_items prior
                        WHERE prior.author_user_id = :authorUserId
                          AND jsonb_exists(prior.payload, 'authorSnapshotUpdatedAt')
                        ORDER BY prior.updated_at DESC, prior.id DESC
                        LIMIT 1
                    ), '{}'::jsonb) || COALESCE((
                        SELECT jsonb_build_object('subjectName', prior.payload -> 'subjectName')
                        FROM feed_items prior
                        WHERE prior.item_type = 'TUTORING_OPPORTUNITY'
                          AND prior.payload ->> 'subjectId' = (CAST(:payload AS jsonb) ->> 'subjectId')
                          AND prior.payload ->> 'subjectName' IS NOT NULL
                        ORDER BY prior.updated_at DESC, prior.id DESC
                        LIMIT 1
                    ), '{}'::jsonb) || COALESCE((
                        SELECT jsonb_build_object('gradeName', prior.payload -> 'gradeName')
                        FROM feed_items prior
                        WHERE prior.item_type = 'TUTORING_OPPORTUNITY'
                          AND prior.payload ->> 'gradeId' = (CAST(:payload AS jsonb) ->> 'gradeId')
                          AND prior.payload ->> 'gradeName' IS NOT NULL
                        ORDER BY prior.updated_at DESC, prior.id DESC
                        LIMIT 1
                    ), '{}'::jsonb),
                    :sourceVersion, :publishedAt, :sourceUpdatedAt, :now, :now
                )
                ON CONFLICT (item_type, source_id) DO UPDATE SET
                    author_user_id = EXCLUDED.author_user_id,
                    source_status = EXCLUDED.source_status,
                    visibility_status = EXCLUDED.visibility_status,
                    payload = EXCLUDED.payload || CASE
                        WHEN jsonb_exists(feed_items.payload, 'authorSnapshotUpdatedAt') THEN jsonb_build_object(
                            'authorName', feed_items.payload -> 'authorName',
                            'authorAvatarUrl', feed_items.payload -> 'authorAvatarUrl',
                            'authorSnapshotUpdatedAt', feed_items.payload -> 'authorSnapshotUpdatedAt'
                        )
                        ELSE '{}'::jsonb
                    END || CASE
                        WHEN EXCLUDED.payload ->> 'subjectName' IS NULL
                         AND feed_items.payload ->> 'subjectName' IS NOT NULL
                        THEN jsonb_build_object('subjectName', feed_items.payload -> 'subjectName')
                        ELSE '{}'::jsonb
                    END || CASE
                        WHEN EXCLUDED.payload ->> 'gradeName' IS NULL
                         AND feed_items.payload ->> 'gradeName' IS NOT NULL
                        THEN jsonb_build_object('gradeName', feed_items.payload -> 'gradeName')
                        ELSE '{}'::jsonb
                    END,
                    source_version = COALESCE(EXCLUDED.source_version, feed_items.source_version),
                    published_at = EXCLUDED.published_at,
                    source_updated_at = COALESCE(EXCLUDED.source_updated_at, feed_items.source_updated_at),
                    updated_at = EXCLUDED.updated_at
                WHERE
                    (EXCLUDED.source_version IS NOT NULL
                     AND (feed_items.source_version IS NULL OR EXCLUDED.source_version >= feed_items.source_version))
                    OR (EXCLUDED.source_version IS NULL AND feed_items.source_version IS NULL
                        AND (feed_items.source_updated_at IS NULL OR EXCLUDED.source_updated_at IS NULL
                             OR EXCLUDED.source_updated_at >= feed_items.source_updated_at))
                """, parameters);
    }

    @Override
    public void updateItemVisibility(
            FeedItemType itemType,
            UUID sourceId,
            String sourceStatus,
            FeedVisibility visibility,
            Instant sourceUpdatedAt) {
        jdbc.update(
                """
                UPDATE feed_items
                   SET source_status = :sourceStatus,
                       visibility_status = :visibility,
                       source_updated_at = COALESCE(:sourceUpdatedAt, source_updated_at),
                       updated_at = :now
                 WHERE item_type = :itemType AND source_id = :sourceId
                   AND (source_updated_at IS NULL OR :sourceUpdatedAt IS NULL OR :sourceUpdatedAt >= source_updated_at)
                """,
                new MapSqlParameterSource()
                        .addValue("sourceStatus", sourceStatus)
                        .addValue("visibility", visibility.name())
                        .addValue("sourceUpdatedAt", timestamp(sourceUpdatedAt))
                        .addValue("now", Timestamp.from(clock.instant()))
                        .addValue("itemType", itemType.name())
                        .addValue("sourceId", sourceId));
    }

    @Override
    public void upsertFollowing(UUID followerUserId, UUID followedUserId, Instant followedAt, Long sourceVersion) {
        jdbc.update(
                """
                INSERT INTO feed_following_projection (
                    follower_user_id, followed_user_id, followed_at, source_version, updated_at
                ) VALUES (:follower, :followed, :followedAt, :sourceVersion, :now)
                ON CONFLICT (follower_user_id, followed_user_id) DO UPDATE SET
                    followed_at = EXCLUDED.followed_at,
                    source_version = COALESCE(EXCLUDED.source_version, feed_following_projection.source_version),
                    updated_at = EXCLUDED.updated_at
                WHERE (EXCLUDED.source_version IS NOT NULL AND
                       (feed_following_projection.source_version IS NULL OR
                        EXCLUDED.source_version >= feed_following_projection.source_version))
                   OR (EXCLUDED.source_version IS NULL AND feed_following_projection.source_version IS NULL
                       AND EXCLUDED.followed_at >= feed_following_projection.followed_at)
                """,
                new MapSqlParameterSource()
                        .addValue("follower", followerUserId)
                        .addValue("followed", followedUserId)
                        .addValue("followedAt", Timestamp.from(followedAt))
                        .addValue("sourceVersion", sourceVersion)
                        .addValue("now", Timestamp.from(clock.instant())));
    }

    @Override
    public void deleteFollowing(UUID followerUserId, UUID followedUserId) {
        jdbc.update(
                """
                DELETE FROM feed_following_projection
                 WHERE follower_user_id = :follower AND followed_user_id = :followed
                """,
                new MapSqlParameterSource().addValue("follower", followerUserId).addValue("followed", followedUserId));
    }

    @Override
    public boolean hasAuthorSnapshot(UUID authorUserId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM feed_author_snapshots WHERE author_user_id = :userId)",
                Map.of("userId", authorUserId),
                Boolean.class));
    }

    @Override
    public void updateAuthorSnapshot(UUID authorUserId, String displayName, String avatarUrl, Instant sourceUpdatedAt) {
        Map<String, Object> authorFields = new LinkedHashMap<>();
        authorFields.put("authorName", displayName);
        authorFields.put("authorAvatarUrl", avatarUrl);
        authorFields.put("authorSnapshotUpdatedAt", sourceUpdatedAt == null ? null : sourceUpdatedAt.toString());
        jdbc.update(
                """
                INSERT INTO feed_author_snapshots (author_user_id, payload, source_updated_at)
                VALUES (:userId, CAST(:payload AS jsonb), :updatedAt)
                ON CONFLICT (author_user_id) DO UPDATE
                  SET payload = EXCLUDED.payload, source_updated_at = EXCLUDED.source_updated_at
                WHERE feed_author_snapshots.source_updated_at <= EXCLUDED.source_updated_at
                """,
                new MapSqlParameterSource()
                        .addValue("userId", authorUserId)
                        .addValue("payload", json(authorFields))
                        .addValue(
                                "updatedAt",
                                Timestamp.from(sourceUpdatedAt == null ? clock.instant() : sourceUpdatedAt)));
        String orderingPredicate = sourceUpdatedAt == null
                ? ""
                : " AND (payload ->> 'authorSnapshotUpdatedAt' IS NULL OR "
                        + "CAST(payload ->> 'authorSnapshotUpdatedAt' AS timestamptz) <= :sourceUpdatedAt)";
        jdbc.update(
                """
                UPDATE feed_items
                   SET payload = payload || CAST(:authorFields AS jsonb),
                       updated_at = :now
                 WHERE author_user_id = :authorUserId
                """ + orderingPredicate,
                new MapSqlParameterSource()
                        .addValue("authorFields", json(authorFields))
                        .addValue("now", Timestamp.from(clock.instant()))
                        .addValue("authorUserId", authorUserId)
                        .addValue("sourceUpdatedAt", timestamp(sourceUpdatedAt)));
    }

    @Override
    public void updateTaxonomyLabel(FeedItemType itemType, UUID taxonomyId, String labelField, String name) {
        if (!"subjectName".equals(labelField) && !"gradeName".equals(labelField)) {
            throw new IllegalArgumentException("unsupported taxonomy label field");
        }
        String idField = "subjectName".equals(labelField) ? "subjectId" : "gradeId";
        String sql = """
                UPDATE feed_items
                   SET payload = jsonb_set(payload, '{%s}', to_jsonb(CAST(:name AS text)), true),
                       updated_at = :now
                 WHERE item_type = :itemType AND payload ->> '%s' = :taxonomyId
                """.formatted(labelField, idField);
        jdbc.update(
                sql,
                new MapSqlParameterSource()
                        .addValue("name", name)
                        .addValue("now", Timestamp.from(clock.instant()))
                        .addValue("itemType", itemType.name())
                        .addValue("taxonomyId", taxonomyId.toString()));
    }

    private FeedItemView view(ResultSet rs) throws SQLException {
        try {
            Map<String, Object> payload = objectMapper.readValue(rs.getString("payload"), PAYLOAD_TYPE);
            return new FeedItemView(
                    rs.getObject("id", UUID.class),
                    FeedItemType.valueOf(rs.getString("item_type")),
                    rs.getObject("source_id", UUID.class),
                    rs.getObject("author_user_id", UUID.class),
                    rs.getInt("followed_bucket") == 0,
                    rs.getTimestamp("published_at").toInstant(),
                    payload);
        } catch (JsonProcessingException ex) {
            throw new SQLException("Could not read Feed card payload", ex);
        }
    }

    private String json(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not serialize Feed projection payload", ex);
        }
    }

    private static Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }
}
