package com.tutornet.profile.adapter.out.persistence;

import static com.tutornet.profile.adapter.out.persistence.ProfileReadStore.id;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.in.dto.Responses.*;
import com.tutornet.profile.application.port.out.IdentityClient;
import com.tutornet.profile.application.port.out.IdentityClient.AccessContext;
import com.tutornet.profile.application.port.out.ProfileQueries;
import com.tutornet.profile.domain.profile.Visibility;
import java.util.*;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
public class JpaProfileQueries implements ProfileQueries {
    private final ObjectMapper mapper;
    private final ProfileReadStore db;
    private final LocationService locations;
    private final IdentityClient identity;

    public JpaProfileQueries(
            ProfileReadStore db, LocationService locations, IdentityClient identity, ObjectMapper mapper) {
        this.mapper = mapper;
        this.db = db;
        this.locations = locations;
        this.identity = identity;
    }

    private Map<String, Object> mineMap(UUID user, AccessContext access) {
        return detail(db.profile(user, false), access, false, null);
    }

    private Map<String, Object> publicTutorMap(UUID user) {
        return publicDetail(user, "TUTOR");
    }

    private Map<String, Object> publicLearnerMap(UUID user) {
        return publicDetail(user, "LEARNER");
    }

    private Map<String, Object> publicDetail(UUID user, String role) {
        var p = db.one("SELECT * FROM user_profiles WHERE user_id=?", user);
        String table = role.equals("TUTOR") ? "tutor_profiles" : "learner_profiles";
        var ext = db.rows("SELECT * FROM " + table + " WHERE user_profile_id=?", id(p));
        if (ext.isEmpty()
                || !visible(p, ext.getFirst(), role, true).visibility().equals("PUBLIC")) throw ApiException.missing();
        return detail(p, new AccessContext(user, Set.of(role), true, 1L), true, role);
    }

    private Map<String, Object> adminDetailMap(UUID user) {
        var access = identity.fetch(user);
        return detail(db.one("SELECT * FROM user_profiles WHERE user_id=?", user), access, false, null);
    }

    public Map<String, Object> detail(Map<String, Object> p, AccessContext access, boolean publicly, String role) {
        UUID pid = id(p), user = (UUID) p.get("userId");
        Map<String, Object> result = new LinkedHashMap<>();
        if (!publicly) result.put("profileId", pid);
        result.put("userId", user);
        result.put("fullName", p.get("fullName"));
        if (!publicly) result.put("onboardingStatus", p.get("fullName") == null ? "PENDING" : "COMPLETED");
        result.put("bio", p.get("bio"));
        result.put("avatarUrl", p.get("avatarObjectKey") == null ? null : "/api/v1/profiles/" + user + "/avatar");
        result.put("location", p.get("locationId") == null ? null : locations.get((UUID) p.get("locationId")));
        result.put(
                "educations",
                db.rows(
                        "SELECT id,institution_name,degree,field_of_study,start_year,end_year,description FROM"
                                + " educations WHERE user_profile_id=? ORDER BY created_at,id",
                        pid));
        for (String kind : List.of("learner", "tutor")) {
            if (publicly && !kind.equalsIgnoreCase(role)) continue;
            var rows = db.rows("SELECT * FROM " + kind + "_profiles WHERE user_profile_id=?", pid);
            if (rows.isEmpty()) {
                result.put(kind, null);
                continue;
            }
            var e = rows.getFirst();
            Map<String, Object> ext = new LinkedHashMap<>();
            if (kind.equals("learner")) ext.put("currentGrade", e.get("currentGrade"));
            else {
                ext.put("experienceYears", e.get("experienceYears"));
                ext.put("teachingMode", e.get("teachingMode"));
                ext.put("verificationStatus", e.get("verificationStatus"));
                UUID tid = id(e);
                ext.put(
                        "experiences",
                        db.rows(
                                "SELECT id,title,organization,description,start_date,end_date FROM"
                                        + " tutor_experiences WHERE tutor_profile_id=? ORDER BY created_at,id",
                                tid));
                var certificates = db.rows(
                        "SELECT id,certificate_name,issuer,verification_status FROM tutor_certificates"
                                + " WHERE tutor_profile_id=? ORDER BY created_at,id",
                        tid);
                for (var c : certificates)
                    c.put("fileUrl", "/api/v1/tutors/" + user + "/certificates/" + c.get("id") + "/file");
                ext.put("certificates", certificates);
                ext.put(
                        "teachingAreas",
                        db.rows(
                                "SELECT l.id,l.province,l.district FROM locations l JOIN tutor_teaching_areas a ON"
                                        + " a.location_id=l.id WHERE a.tutor_profile_id=? ORDER BY l.id",
                                tid));
                ext.put(
                        "rates",
                        db.rows(
                                "SELECT id,billing_unit,amount FROM tutor_rates WHERE tutor_profile_id=? ORDER BY"
                                        + " billing_unit",
                                tid));
                ext.put("currency", "VND");
            }
            if (!publicly) {
                var v = visible(p, e, kind.toUpperCase(Locale.ROOT), access.permits(kind.toUpperCase(Locale.ROOT)));
                ext.put("visibility", v.visibility());
                ext.put("missingFields", v.missingFields());
            }
            result.put(kind, ext);
        }
        if (!publicly) {
            result.put("createdAt", p.get("createdAt"));
            result.put("updatedAt", p.get("updatedAt"));
        }
        return result;
    }

    private Visibility visible(Map<String, Object> p, Map<String, Object> e, String role, boolean allowed) {
        return role.equals("TUTOR")
                ? Visibility.tutor(
                        (String) p.get("fullName"),
                        (Integer) e.get("experienceYears"),
                        allowed
                                && Set.of("ONLINE", "OFFLINE", "BOTH").contains(e.get("teachingMode"))
                                && (!Boolean.TRUE.equals(e.get("explicitApplication"))
                                        || "VERIFIED".equals(e.get("verificationStatus"))))
                : Visibility.learner((String) p.get("fullName"), (String) e.get("currentGrade"), allowed);
    }

    private String table(boolean education) {
        return education ? "educations" : "tutor_experiences";
    }

    private String fk(boolean education) {
        return education ? "user_profile_id" : "tutor_profile_id";
    }

    private UUID parent(UUID user, boolean education, boolean lock) {
        UUID pid = id(db.profile(user, lock));
        return education ? pid : id(db.tutor(pid));
    }

    public Object list(UUID user, boolean education, UUID child) {
        UUID parent = parent(user, education, false);
        String sql = "SELECT * FROM " + table(education) + " WHERE " + fk(education) + "=?";
        return child == null
                ? db.rows(sql + " ORDER BY created_at,id", parent).stream()
                        .map(x -> childDto(x, education))
                        .toList()
                : childDto(db.one(sql + " AND id=?", parent, child), education);
    }

    public Object list(UUID user, boolean education, UUID child, int page, int size) {
        UUID parent = parent(user, education, false);
        String sql = "SELECT * FROM " + table(education) + " WHERE " + fk(education) + "=?";
        if (child == null) {
            long offset = offset(page, size);
            return db.rows(sql + " ORDER BY created_at,id LIMIT ? OFFSET ?", parent, size, offset).stream()
                        .map(x -> childDto(x, education))
                        .toList();
        }
        return childDto(db.one(sql + " AND id=?", parent, child), education);
    }

    private Object ratesRaw(UUID user) {
        return db.rows(
                "SELECT id,billing_unit,amount,created_at,updated_at FROM tutor_rates WHERE"
                        + " tutor_profile_id=? ORDER BY billing_unit",
                parent(user, false, false));
    }

    private Object areasRaw(UUID user) {
        return db.rows(
                "SELECT l.id,l.province,l.district FROM tutor_teaching_areas a JOIN locations l ON"
                        + " l.id=a.location_id WHERE tutor_profile_id=? ORDER BY l.id",
                parent(user, false, false));
    }

    private Object areasRaw(UUID user, int page, int size) {
        return db.rows(
                "SELECT l.id,l.province,l.district FROM tutor_teaching_areas a JOIN locations l ON"
                        + " l.id=a.location_id WHERE tutor_profile_id=? ORDER BY l.id LIMIT ? OFFSET ?",
                parent(user, false, false),
                size,
                offset(page, size));
    }

    private long offset(int page, int size) {
        if (page < 0 || page > 1_000_000 || size < 1 || size > 100)
            throw new ApiException(400, "MALFORMED_REQUEST", "Invalid page or size");
        return (long) page * size;
    }

    private Object adminListRaw(boolean certificates, int page, int size, String status) {
        if (page < 0 || size < 1 || size > 100)
            throw new ApiException(400, "MALFORMED_REQUEST", "Invalid page or size");
        if (status != null && !Set.of("PENDING", "VERIFIED", "REJECTED").contains(status))
            throw ApiException.invalid("status", "Invalid verification status");
        String from = certificates
                ? "tutor_certificates c JOIN tutor_profiles t ON t.id=c.tutor_profile_id JOIN"
                        + " user_profiles p ON p.id=t.user_profile_id"
                : "user_profiles p LEFT JOIN tutor_profiles t ON t.user_profile_id=p.id";
        String cols = certificates
                ? "c.id,c.certificate_name,c.issuer,c.verification_status,c.verified_by_user_id,c.verified_at,p.user_id"
                : "p.id,p.user_id,p.full_name,t.verification_status";
        List<Object> a = new ArrayList<>();
        if (status != null) a.add(status);
        a.add(size + 1);
        a.add((long) page * size);
        var rows = db.rows(
                "SELECT "
                        + cols
                        + " FROM "
                        + from
                        + (status == null ? "" : " WHERE " + (certificates ? "c" : "t") + ".verification_status=?")
                        + " ORDER BY "
                        + (certificates ? "c.id" : "p.id")
                        + " LIMIT ? OFFSET ?",
                a.toArray());
        boolean next = rows.size() > size;
        if (next) rows = rows.subList(0, size);
        return Map.of("items", rows, "page", page, "size", size, "hasNext", next);
    }

    private Object adminCertificateRaw(UUID cid) {
        return db.one(
                "SELECT"
                        + " c.id,c.certificate_name,c.issuer,c.verification_status,c.verified_by_user_id,c.verified_at,c.created_at,c.updated_at,p.user_id"
                        + " FROM tutor_certificates c JOIN tutor_profiles t ON t.id=c.tutor_profile_id JOIN"
                        + " user_profiles p ON p.id=t.user_profile_id WHERE c.id=?",
                cid);
    }

    private UUID tutor(UUID user, boolean lock) {
        return id(db.tutor(id(db.profile(user, lock))));
    }

    private Map<String, Object> certificate(UUID user, UUID cid, boolean lock) {
        return db.one("SELECT * FROM tutor_certificates WHERE tutor_profile_id=? AND id=?", tutor(user, lock), cid);
    }

    private Map<String, Object> safe(Map<String, Object> row, UUID user) {
        row.remove("objectKey");
        row.put("fileUrl", "/api/v1/tutors/" + user + "/certificates/" + row.get("id") + "/file");
        return row;
    }

    private Object certificatesRaw(UUID user, UUID cid) {
        return certificatesRaw(user, cid, 0, 20);
    }

    private Object certificatesRaw(UUID user, UUID cid, int page, int size) {
        if (cid != null) return safe(certificate(user, cid, false), user);
        return db
                .rows(
                        "SELECT * FROM tutor_certificates WHERE tutor_profile_id=? ORDER BY created_at,id LIMIT ? OFFSET ?",
                        tutor(user, false),
                        size,
                        offset(page, size))
                .stream()
                .map(r -> safe(r, user))
                .toList();
    }

    private Object rateRaw(UUID user, String unit) {
        return db.one(
                "SELECT id,billing_unit,amount,created_at,updated_at FROM tutor_rates WHERE"
                        + " tutor_profile_id=? AND billing_unit=?",
                parent(user, false, false),
                unit);
    }

    public String fileKey(UUID user, UUID cid) {
        String k = cid == null
                ? (String) db.profile(user, false).get("avatarObjectKey")
                : (String) certificate(user, cid, false).get("objectKey");
        if (k == null) throw ApiException.missing();
        return k;
    }

    public Mine mine(UUID user, AccessContext access) {
        return mapper.convertValue(mineMap(user, access), Mine.class);
    }

    public PublicTutor publicTutor(UUID user) {
        return mapper.convertValue(publicTutorMap(user), PublicTutor.class);
    }

    public PublicLearner publicLearner(UUID user) {
        return mapper.convertValue(publicLearnerMap(user), PublicLearner.class);
    }

    public Mine adminDetail(UUID user) {
        return mapper.convertValue(adminDetailMap(user), Mine.class);
    }

    public Object rates(UUID user) {
        return typed(ratesRaw(user), Rate.class);
    }

    public Object areas(UUID user) {
        return typed(areasRaw(user), Location.class);
    }

    public Object areas(UUID user, int page, int size) {
        return typed(areasRaw(user, page, size), Location.class);
    }

    public Object certificates(UUID user, UUID cid) {
        return typed(certificatesRaw(user, cid), Certificate.class);
    }

    public Object certificates(UUID user, UUID cid, int page, int size) {
        return typed(certificatesRaw(user, cid, page, size), Certificate.class);
    }

    public Object rate(UUID user, String unit) {
        return typed(rateRaw(user, unit), Rate.class);
    }

    public Object adminCertificate(UUID id) {
        return typed(adminCertificateRaw(id), AdminCertificate.class);
    }

    private Object childDto(Object row, boolean education) {
        return education ? mapper.convertValue(row, Education.class) : mapper.convertValue(row, Experience.class);
    }

    private Object typed(Object raw, Class<?> type) {
        if (raw instanceof List<?> list)
            return list.stream().map(x -> mapper.convertValue(x, type)).toList();
        return mapper.convertValue(raw, type);
    }

    public Object adminList(boolean certificates, int page, int size, String status) {
        var raw = adminListRaw(certificates, page, size, status);
        return certificates
                ? mapper.convertValue(raw, AdminCertificatePage.class)
                : mapper.convertValue(raw, AdminProfileSummaryPage.class);
    }
}
