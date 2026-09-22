package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.port.in.ProfileServicePort;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
public class TutorController {
    private final ProfileServicePort service;
    private final AccessPolicy policy;

    public TutorController(ProfileServicePort service, AccessPolicy policy) {
        this.service = service;
        this.policy = policy;
    }

    @GetMapping("/api/v1/tutors/{userId}")
    public Object get(@PathVariable UUID userId) {
        policy.visibleOwner(userId, "TUTOR");
        return service.publicTutor(userId);
    }
}
