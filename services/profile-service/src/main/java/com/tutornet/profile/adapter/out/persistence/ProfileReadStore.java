package com.tutornet.profile.adapter.out.persistence;

import com.tutornet.profile.application.error.ApiException;
import jakarta.persistence.*;
import java.sql.Timestamp;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class ProfileReadStore {
    @PersistenceContext
    private EntityManager em;

    public List<Map<String, Object>> rows(String sql, Object... args) {
        var q = em.createNativeQuery(sql, Tuple.class);
        for (int i = 0; i < args.length; i++) q.setParameter(i + 1, args[i]);
        List<Tuple> tuples = q.getResultList();
        return tuples.stream()
                .map(t -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    for (var e : t.getElements()) {
                        Object v = t.get(e);
                        if (v instanceof Timestamp d) v = d.toInstant().toString();
                        if (v instanceof java.sql.Date d) v = d.toLocalDate().toString();
                        m.put(camel(e.getAlias()), v);
                    }
                    return m;
                })
                .toList();
    }

    public Map<String, Object> one(String sql, Object... args) {
        var r = rows(sql, args);
        if (r.isEmpty()) throw ApiException.missing();
        return r.getFirst();
    }

    public Map<String, Object> profile(UUID user, boolean lock) {
        var r = rows("SELECT * FROM user_profiles WHERE user_id=?" + (lock ? " FOR UPDATE" : ""), user);
        if (r.isEmpty())
            throw new ApiException(409, "PROFILE_NOT_READY", "Identity event has not provisioned the profile yet");
        return r.getFirst();
    }

    public Map<String, Object> tutor(UUID profile) {
        var r = rows("SELECT * FROM tutor_profiles WHERE user_profile_id=?", profile);
        if (r.isEmpty()) throw new ApiException(409, "TUTOR_NOT_READY", "Create the Tutor extension first");
        return r.getFirst();
    }

    public static UUID id(Map<String, Object> x) {
        return (UUID) x.get("id");
    }

    private static String camel(String s) {
        var b = new StringBuilder();
        boolean upper = false;
        for (char c : s.toCharArray()) {
            if (c == '_') upper = true;
            else {
                b.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return b.toString();
    }
}
