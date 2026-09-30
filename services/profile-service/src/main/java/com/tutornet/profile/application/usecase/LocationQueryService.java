package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.port.in.LocationQueryPort;
import com.tutornet.profile.application.port.out.Locations;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class LocationQueryService implements LocationQueryPort {
    private final Locations locations;

    public LocationQueryService(Locations locations) {
        this.locations = locations;
    }

    public Locations.LocationPage list(String province, String district, int page, int size) {
        return locations.list(province, district, page, size);
    }

    public Locations.LocationDto get(UUID id) {
        return locations.get(id);
    }
}
