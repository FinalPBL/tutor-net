package com.tutornet.profile.application.usecase;

import com.tutornet.profile.adapter.out.persistence.ProfileReadStore;
import com.tutornet.profile.adapter.out.persistence.entity.SearchProfileExportItemEntity;
import com.tutornet.profile.adapter.out.persistence.entity.SearchProfileExportSessionEntity;
import com.tutornet.profile.adapter.out.persistence.repository.SearchProfileExportItemRepository;
import com.tutornet.profile.adapter.out.persistence.repository.SearchProfileExportSessionRepository;
import com.tutornet.profile.adapter.out.persistence.repository.SearchProfileRevisionRepository;
import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.in.dto.Responses.PublicTutor;
import com.tutornet.profile.application.port.out.ProfileQueries;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class ProfileSearchExportService {
    public record Page(UUID snapshotId, List<JsonNode> items, String nextCursor) {}

    static Map<String, Object> snapshotEnvelope(UUID userId, long revision, Map<String, Object> snapshot) {
        var envelope = new LinkedHashMap<String, Object>();
        envelope.put("id", userId);
        envelope.put("revision", revision);
        envelope.put("snapshot", snapshot);
        return envelope;
    }

    private final ProfileReadStore db;
    private final ProfileQueries profiles;
    private final SearchProfileRevisionRepository revisions;
    private final SearchProfileExportSessionRepository sessions;
    private final SearchProfileExportItemRepository items;
    private final ObjectMapper json;
    private final Clock clock;
    private final Duration ttl;

    public ProfileSearchExportService(
            ProfileReadStore db,
            ProfileQueries profiles,
            SearchProfileRevisionRepository revisions,
            SearchProfileExportSessionRepository sessions,
            SearchProfileExportItemRepository items,
            ObjectMapper json,
            Clock clock,
            @Value("${search.export.ttl:PT1H}") Duration ttl) {
        this.db = db;
        this.profiles = profiles;
        this.revisions = revisions;
        this.sessions = sessions;
        this.items = items;
        this.json = json;
        this.clock = clock;
        this.ttl = ttl;
    }

    @Transactional
    public Page page(String source, UUID snapshotId, String cursor) {
        if (!"PROFILE".equals(source)) throw new ApiException(400, "INVALID_SOURCE", "Use PROFILE");
        int after = parseCursor(cursor);
        UUID id = snapshotId == null ? materialize() : snapshotId;
        var session = sessions.findById(id)
                .orElseThrow(() -> new ApiException(404, "EXPORT_NOT_FOUND", "Unknown snapshot"));
        if (!session.expiresAt().isAfter(Instant.now(clock)))
            throw new ApiException(410, "EXPORT_EXPIRED", "Snapshot expired");
        var rows = items.findTop500BySnapshotIdAndOrdinalGreaterThanOrderByOrdinalAsc(id, after);
        var output = rows.stream().map(row -> json.readTree(row.snapshotJson())).toList();
        String next = rows.size() == 500 ? Integer.toString(rows.getLast().ordinal()) : null;
        return new Page(id, output, next);
    }

    private UUID materialize() {
        UUID snapshotId = UUID.randomUUID();
        Instant expiresAt = Instant.now(clock).plus(ttl);
        sessions.save(new SearchProfileExportSessionEntity(snapshotId, expiresAt));
        var users = db.rows("SELECT user_id FROM user_profiles ORDER BY user_id");
        var created = new ArrayList<SearchProfileExportItemEntity>();
        int ordinal = 0;
        for (var row : users) {
            UUID userId = (UUID) row.get("userId");
            var revision = revisions.findForUpdateByUserId(userId).orElse(null);
            long value;
            if (revision == null) {
                revision = new com.tutornet.profile.adapter.out.persistence.entity.SearchProfileRevisionEntity(userId);
                value = revision.nextRevision();
                revisions.saveAndFlush(revision);
            } else {
                value = revision.currentRevision();
            }
            try {
                created.add(new SearchProfileExportItemEntity(
                        UUID.randomUUID(), snapshotId, ordinal++, userId, value,
                        json.writeValueAsString(snapshotEnvelope(userId, value, snapshot(userId)))));
            } catch (Exception e) {
                throw new ApiException(500, "EXPORT_SERIALIZATION_FAILED", "Could not serialize profile snapshot");
            }
        }
        items.saveAll(created);
        return snapshotId;
    }

    private Map<String, Object> snapshot(UUID userId) {
        var result = new LinkedHashMap<String, Object>();
        try {
            PublicTutor tutor = profiles.publicTutor(userId);
            var body = new LinkedHashMap<String, Object>();
            body.put("visible", true);
            body.put("fullName", tutor.fullName());
            body.put("bio", tutor.bio());
            body.put("areaIds", tutor.tutor().teachingAreas().stream().map(x -> UUID.fromString(x.id())).toList());
            body.put("modes", tutor.tutor().teachingMode().equals("BOTH")
                    ? List.of("ONLINE", "OFFLINE") : List.of(tutor.tutor().teachingMode()));
            body.put("rates", tutor.tutor().rates().stream().map(rate -> Map.of(
                    "amount", rate.amount(), "currency", "VND", "billingUnit", rate.billingUnit())).toList());
            result.putAll(body);
        } catch (ApiException hidden) {
            result.put("visible", false);
        }
        return result;
    }

    private static int parseCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) return -1;
        try {
            int value = Integer.parseInt(cursor);
            if (value < 0) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException e) {
            throw new ApiException(400, "INVALID_CURSOR", "Cursor must be a nonnegative ordinal");
        }
    }
}
