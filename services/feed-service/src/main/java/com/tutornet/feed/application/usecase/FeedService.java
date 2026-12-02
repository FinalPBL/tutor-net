package com.tutornet.feed.application.usecase;

import com.tutornet.feed.application.port.in.FeedEvent;
import com.tutornet.feed.application.port.in.FeedEventUseCasePort;
import com.tutornet.feed.application.port.in.FeedItemView;
import com.tutornet.feed.application.port.in.FeedPage;
import com.tutornet.feed.application.port.in.FeedQuery;
import com.tutornet.feed.application.port.in.FeedQueryUseCasePort;
import com.tutornet.feed.application.port.out.FeedProjectionPort;
import com.tutornet.feed.application.port.out.FeedQueryPort;
import com.tutornet.feed.application.port.out.ProfileAuthorPort;
import com.tutornet.feed.domain.FeedCursor;
import com.tutornet.feed.domain.FeedItemType;
import com.tutornet.feed.domain.FeedProjection;
import com.tutornet.feed.domain.FeedVisibility;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class FeedService implements FeedQueryUseCasePort, FeedEventUseCasePort {
    private static final int DEFAULT_PAGE_SIZE = 20;

    private final FeedQueryPort queries;
    private final FeedProjectionPort projections;

    private final Optional<ProfileAuthorPort> profile;

    public FeedService(FeedQueryPort queries, FeedProjectionPort projections, Optional<ProfileAuthorPort> profile) {
        this.queries = queries;
        this.projections = projections;
        this.profile = profile;
    }

    @Override
    public FeedPage getFeed(UUID viewerUserId, FeedQuery query) {
        if (viewerUserId == null) throw new IllegalArgumentException("viewerUserId is required");
        if (query == null) query = new FeedQuery(null, DEFAULT_PAGE_SIZE, null);
        FeedCursor cursor = decodeCursor(query.cursor(), viewerUserId, query.itemType());
        List<FeedItemView> fetched =
                queries.findVisibleItems(viewerUserId, query.itemType(), cursor, query.limit() + 1);
        boolean hasMore = fetched.size() > query.limit();
        List<FeedItemView> page = hasMore ? new ArrayList<>(fetched.subList(0, query.limit())) : fetched;
        String nextCursor = hasMore && !page.isEmpty()
                ? encodeCursor(viewerUserId, query.itemType(), page.get(page.size() - 1))
                : null;
        return new FeedPage(page, nextCursor, hasMore);
    }

    @Override
    public boolean supports(String eventType) {
        return switch (eventType) {
            case "social-content.post.created.v1",
                    "social-content.post.updated.v1",
                    "social-content.post.moderated.v1",
                    "social-content.post.deleted.v1",
                    "social-content.post.engagement-updated.v1",
                    "marketplace.opportunity.created",
                    "marketplace.opportunity.updated",
                    "marketplace.offer.accepted",
                    "marketplace.opportunity.cancelled",
                    "social-graph.follow.created.v1",
                    "social-graph.follow.deleted.v1",
                    "social-graph.follow.unfollowed.v1",
                    "profile.changed",
                    "skill.subject.created",
                    "skill.subject.updated",
                    "skill.grade.created",
                    "skill.grade.updated" -> true;
            default -> false;
        };
    }

    @Override
    public void consume(FeedEvent event) {
        Map<String, Object> payload = event.payload();
        switch (event.eventType()) {
            case "social-content.post.created.v1",
                    "social-content.post.updated.v1",
                    "social-content.post.moderated.v1",
                    "social-content.post.deleted.v1",
                    "social-content.post.engagement-updated.v1" -> projectPost(payload, event.occurredAt());
            case "marketplace.opportunity.created", "marketplace.opportunity.updated" ->
                projectOpportunity(payload, event.occurredAt());
            case "marketplace.offer.accepted" ->
                updateVisibility(
                        FeedItemType.TUTORING_OPPORTUNITY,
                        requiredUuid(payload, "opportunityId"),
                        "CLOSED",
                        FeedVisibility.HIDDEN,
                        event.occurredAt());
            case "marketplace.opportunity.cancelled" ->
                updateVisibility(
                        FeedItemType.TUTORING_OPPORTUNITY,
                        requiredUuid(payload, "opportunityId"),
                        "CANCELLED",
                        FeedVisibility.HIDDEN,
                        event.occurredAt());
            case "social-graph.follow.created.v1" ->
                projections.upsertFollowing(
                        requiredUuid(payload, "followerUserId"),
                        requiredUuid(payload, "followedUserId"),
                        instant(payload.get("followedAt"), event.occurredAt()),
                        optionalLong(payload.get("sourceVersion")));
            case "social-graph.follow.deleted.v1", "social-graph.follow.unfollowed.v1" ->
                projections.deleteFollowing(
                        requiredUuid(payload, "followerUserId"), requiredUuid(payload, "followedUserId"));
            case "profile.changed" -> updateAuthor(payload, event.occurredAt());
            case "skill.subject.created", "skill.subject.updated" ->
                updateTaxonomy(payload, "subjectId", "subjectName");
            case "skill.grade.created", "skill.grade.updated" -> updateTaxonomy(payload, "gradeId", "gradeName");
            default -> throw new IllegalArgumentException("Unsupported Feed event type: " + event.eventType());
        }
    }

    private void projectPost(Map<String, Object> event, Instant occurredAt) {
        UUID postId = requiredUuid(event, "postId");
        UUID authorId = requiredUuid(event, "authorUserId");
        if (profile.isPresent() && !projections.hasAuthorSnapshot(authorId)) {
            fetchAuthor(authorId, occurredAt);
        }
        String status = requiredText(event, "status").toUpperCase(Locale.ROOT);
        FeedVisibility visibility =
                switch (status) {
                    case "ACTIVE", "PUBLIC" -> FeedVisibility.VISIBLE;
                    case "DELETED" -> FeedVisibility.REMOVED;
                    default -> FeedVisibility.HIDDEN;
                };
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("contentPreview", preview(text(event.get("content")), 500));
        payload.put("imageObjectKey", event.get("imageObjectKey"));
        long likes = nonNegativeLong(event.get("likeCount"));
        long comments = nonNegativeLong(event.get("commentCount"));
        payload.put("likeCount", likes);
        payload.put("commentCount", comments);
        payload.put("engagement", Map.of("likes", likes, "comments", comments));
        payload.put("authorName", null);
        payload.put("authorAvatarUrl", null);
        projections.upsertItem(new FeedProjection(
                FeedItemType.SOCIAL_POST,
                postId,
                authorId,
                status,
                visibility,
                payload,
                optionalLong(event.get("sourceVersion")),
                instant(event.get("createdAt"), occurredAt),
                occurredAt));
    }

    private void projectOpportunity(Map<String, Object> event, Instant occurredAt) {
        UUID opportunityId = requiredUuid(event, "opportunityId");
        UUID learnerId = requiredUuid(event, "learnerUserId");
        String status = text(event.get("status"));
        if (status == null) status = "OPEN";
        status = status.toUpperCase(Locale.ROOT);
        FeedVisibility visibility = "OPEN".equals(status) ? FeedVisibility.VISIBLE : FeedVisibility.HIDDEN;

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", text(event.get("title")));
        payload.put("descriptionPreview", preview(text(event.get("description")), 500));
        payload.put("subjectId", text(event.get("subjectId")));
        payload.put("subjectName", text(event.get("subjectName")));
        payload.put("gradeId", text(event.get("gradeId")));
        payload.put("gradeName", text(event.get("gradeName")));
        payload.put("teachingMode", text(event.get("teachingMode")));
        payload.put("locationSummary", locationSummary(text(event.get("district")), text(event.get("province"))));
        payload.put("onlinePlatform", text(event.get("onlinePlatform")));
        payload.put("sessionsPerWeek", event.get("sessionsPerWeek"));
        payload.put("feeSummary", feeSummary(event));
        payload.put("authorName", text(event.get("authorName")));
        payload.put("authorAvatarUrl", text(event.get("authorAvatarUrl")));

        projections.upsertItem(new FeedProjection(
                FeedItemType.TUTORING_OPPORTUNITY,
                opportunityId,
                learnerId,
                status,
                visibility,
                payload,
                optionalLong(event.get("sourceVersion")),
                instant(event.get("createdAt"), occurredAt),
                occurredAt));
    }

    private void updateVisibility(
            FeedItemType type, UUID sourceId, String status, FeedVisibility visibility, Instant updatedAt) {
        projections.updateItemVisibility(type, sourceId, status, visibility, updatedAt);
    }

    private void updateAuthor(Map<String, Object> event, Instant occurredAt) {
        UUID userId = requiredUuid(event, "userId");
        if (profile.isPresent()) {
            fetchAuthor(userId, occurredAt);
            return;
        }
        if (!event.containsKey("displayName") && !event.containsKey("avatarUrl")) return;
        projections.updateAuthorSnapshot(
                userId,
                text(event.get("displayName")),
                text(event.get("avatarUrl")),
                instant(event.get("updatedAt"), occurredAt));
    }

    private void fetchAuthor(UUID userId, Instant occurredAt) {
        profile.orElseThrow()
                .find(userId)
                .ifPresent(author -> projections.updateAuthorSnapshot(
                        userId,
                        author.displayName(),
                        author.avatarUrl(),
                        author.updatedAt() == null ? occurredAt : author.updatedAt()));
    }

    private void updateTaxonomy(Map<String, Object> event, String idField, String labelField) {
        String name = text(event.get("name"));
        if (name == null || name.isBlank()) return;
        projections.updateTaxonomyLabel(
                FeedItemType.TUTORING_OPPORTUNITY, requiredUuid(event, idField), labelField, name);
    }

    private static String encodeCursor(UUID viewer, FeedItemType type, FeedItemView item) {
        String value = String.join(
                "~",
                "1",
                viewer.toString(),
                type == null ? "*" : type.name(),
                item.followedAuthor() ? "0" : "1",
                Long.toString(item.publishedAt().toEpochMilli()),
                item.itemId().toString());
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static FeedCursor decodeCursor(String value, UUID viewer, FeedItemType type) {
        if (value == null || value.isBlank()) return null;
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
            String[] parts = decoded.split("~", -1);
            if (parts.length != 6
                    || !"1".equals(parts[0])
                    || !viewer.toString().equals(parts[1])
                    || !(type == null ? "*" : type.name()).equals(parts[2])) {
                throw new IllegalArgumentException("cursor does not match this feed query");
            }
            return new FeedCursor(
                    Integer.parseInt(parts[3]),
                    Instant.ofEpochMilli(Long.parseLong(parts[4])),
                    UUID.fromString(parts[5]));
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("cursor is invalid or belongs to a different feed query", ex);
        }
    }

    private static String feeSummary(Map<String, Object> event) {
        if (Boolean.TRUE.equals(event.get("feeNegotiable"))) return "Negotiable";
        Object amount = event.get("feeAmount");
        if (amount == null) return null;
        String unit = text(event.get("feeUnit"));
        String value = amount instanceof BigDecimal decimal
                ? decimal.stripTrailingZeros().toPlainString()
                : amount.toString();
        return unit == null ? value + " VND" : value + " VND / " + unit.toLowerCase(Locale.ROOT);
    }

    private static String locationSummary(String district, String province) {
        if (district == null) return province;
        return province == null ? district : district + ", " + province;
    }

    private static String preview(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) return value;
        int end = value.offsetByCodePoints(0, maxLength);
        return value.substring(0, end).stripTrailing() + "...";
    }

    private static UUID requiredUuid(Map<String, Object> values, String key) {
        String value = text(values.get(key));
        if (value == null || value.isBlank()) throw new IllegalArgumentException(key + " is required in feed event");
        return UUID.fromString(value);
    }

    private static String requiredText(Map<String, Object> values, String key) {
        String value = text(values.get(key));
        if (value == null || value.isBlank()) throw new IllegalArgumentException(key + " is required in feed event");
        return value;
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    private static Instant instant(Object value, Instant fallback) {
        if (value instanceof Instant instant) return instant;
        if (value instanceof java.util.Date date) return date.toInstant();
        String text = text(value);
        return text == null || text.isBlank() ? fallback : Instant.parse(text);
    }

    private static Long optionalLong(Object value) {
        if (value == null) return null;
        if (value instanceof Number number) return number.longValue();
        String text = text(value);
        return text == null || text.isBlank() ? null : Long.parseLong(text);
    }

    private static long nonNegativeLong(Object value) {
        Long parsed = optionalLong(value);
        return parsed == null ? 0L : Math.max(0L, parsed);
    }
}
