package com.tutornet.profile.adapter.out.persistence;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.out.Locations;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class LocationService implements Locations {
    private final ProfileReadStore db;

    public LocationService(ProfileReadStore db) {
        this.db = db;
    }

    public boolean exists(UUID id) {
        return !db.rows("SELECT id FROM locations WHERE id=?", id).isEmpty();
    }

    public void require(UUID id) {
        if (id != null && !exists(id)) throw ApiException.invalid("locationId", "Location does not exist");
    }

    public LocationDto get(UUID id) {
        return dto(db.one("SELECT id,province,district FROM locations WHERE id=?", id));
    }

    private LocationDto dto(Map<String, Object> x) {
        return new LocationDto((UUID) x.get("id"), (String) x.get("province"), (String) x.get("district"));
    }

    public LocationPage list(String province, String district, int page, int size) {
        if (page < 0 || size < 1 || size > 100)
            throw new ApiException(400, "MALFORMED_REQUEST", "Invalid page or size");
        String sql = "SELECT id,province,district FROM locations WHERE 1=1";
        List<Object> args = new ArrayList<>();
        if (province != null) {
            sql += " AND province=?";
            args.add(province);
        }
        if (district != null) {
            sql += " AND district=?";
            args.add(district);
        }
        args.add(size + 1);
        args.add((long) page * size);
        var rows = db.rows(sql + " ORDER BY id LIMIT ? OFFSET ?", args.toArray());
        boolean next = rows.size() > size;
        return new LocationPage(rows.stream().limit(size).map(this::dto).toList(), page, size, next);
    }
}
