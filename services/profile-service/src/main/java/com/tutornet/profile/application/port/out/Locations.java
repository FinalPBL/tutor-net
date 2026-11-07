package com.tutornet.profile.application.port.out;

import java.util.*;

public interface Locations {
    record LocationDto(UUID id, String province, String district) {}

    record LocationPage(List<LocationDto> items, int page, int size, boolean hasNext) {}

    LocationDto get(UUID id);

    void require(UUID id);

    boolean exists(UUID id);

    LocationPage list(String province, String district, int page, int size);
}
