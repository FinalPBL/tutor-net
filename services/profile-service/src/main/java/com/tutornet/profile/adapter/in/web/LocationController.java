package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.port.out.Locations;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/locations")
public class LocationController {
    private final com.tutornet.profile.application.port.in.LocationQueryPort service;

    public LocationController(com.tutornet.profile.application.port.in.LocationQueryPort service) {
        this.service = service;
    }

    @GetMapping
    public Locations.LocationPage list(
            @RequestParam(required = false) String province,
            @RequestParam(required = false) String district,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(province, district, page, size);
    }

    @GetMapping("/{id}")
    public Locations.LocationDto get(@PathVariable UUID id) {
        return service.get(id);
    }
}
