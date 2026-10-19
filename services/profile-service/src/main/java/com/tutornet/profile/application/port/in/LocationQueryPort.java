package com.tutornet.profile.application.port.in;

import com.tutornet.profile.application.port.out.Locations;
import java.util.UUID;

public interface LocationQueryPort {
    Locations.LocationPage list(String province, String district, int page, int size);

    Locations.LocationDto get(UUID id);
}
