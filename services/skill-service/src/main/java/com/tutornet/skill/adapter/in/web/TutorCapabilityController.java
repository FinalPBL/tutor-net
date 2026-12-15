package com.tutornet.skill.adapter.in.web;

import com.tutornet.skill.adapter.in.web.dto.TutorCapabilityDto;
import com.tutornet.skill.application.port.in.TutorCapabilityServicePort;
import com.tutornet.skill.application.port.in.TutorCapabilityServicePort.WriteActor;
import com.tutornet.skill.domain.TeachingPair;
import com.tutornet.skill.domain.TutorCapability;
import com.tutornet.skill.platform.security.CurrentActorProvider;
import jakarta.validation.Valid;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class TutorCapabilityController {

    private static final String OWN_CAPABILITY = "hasRole('TUTOR') and #tutorUserId.toString() == authentication.name";

    private final TutorCapabilityServicePort tutorCapabilityService;
    private final CurrentActorProvider actorProvider;

    public TutorCapabilityController(
            TutorCapabilityServicePort tutorCapabilityService, CurrentActorProvider actorProvider) {
        this.tutorCapabilityService = tutorCapabilityService;
        this.actorProvider = actorProvider;
    }

    // A tutor may change only their own capability; the JWT subject is the Identity user id.
    @PutMapping({"/tutors/{tutorUserId}/teaching-pairs", "/tutors/{tutorUserId}/capabilities"})
    @PreAuthorize(OWN_CAPABILITY)
    public ResponseEntity<TutorCapabilityDto.TutorCapabilityResponse> declareTeachingPairs(
            @PathVariable UUID tutorUserId,
            @Valid @RequestBody TutorCapabilityDto.DeclareTeachingPairsRequest request) {
        return response(tutorCapabilityService.declareTeachingPairs(actor(), tutorUserId, pairs(request)));
    }

    @PutMapping("/tutors/{tutorUserId}/skills")
    @PreAuthorize(OWN_CAPABILITY)
    public ResponseEntity<TutorCapabilityDto.TutorCapabilityResponse> declareSkills(
            @PathVariable UUID tutorUserId, @Valid @RequestBody TutorCapabilityDto.DeclareSkillsRequest request) {
        return response(tutorCapabilityService.declareSkills(actor(), tutorUserId, request.skillIds()));
    }

    @PutMapping("/admin/tutors/{tutorUserId}/teaching-pairs")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TutorCapabilityDto.TutorCapabilityResponse> adminDeclareTeachingPairs(
            @PathVariable UUID tutorUserId,
            @Valid @RequestBody TutorCapabilityDto.DeclareTeachingPairsRequest request) {
        return response(tutorCapabilityService.adminDeclareTeachingPairs(actor(), tutorUserId, pairs(request)));
    }

    @PutMapping("/admin/tutors/{tutorUserId}/skills")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<TutorCapabilityDto.TutorCapabilityResponse> adminDeclareSkills(
            @PathVariable UUID tutorUserId, @Valid @RequestBody TutorCapabilityDto.DeclareSkillsRequest request) {
        return response(tutorCapabilityService.adminDeclareSkills(actor(), tutorUserId, request.skillIds()));
    }

    @GetMapping({"/tutors/{tutorUserId}/capability", "/tutors/{tutorUserId}/capabilities"})
    public ResponseEntity<TutorCapabilityDto.TutorCapabilityResponse> getCapability(@PathVariable UUID tutorUserId) {
        return response(tutorCapabilityService.getCapabilityByTutor(tutorUserId));
    }

    private WriteActor actor() {
        var current = actorProvider.current();
        return current.authenticated() ? new WriteActor(current.id(), current.authorities()) : null;
    }

    private static Set<TeachingPair> pairs(TutorCapabilityDto.DeclareTeachingPairsRequest request) {
        return request.teachingPairs().stream()
                .map(TutorCapabilityDto.TeachingPairDto::toDomain)
                .collect(Collectors.toSet());
    }

    private static ResponseEntity<TutorCapabilityDto.TutorCapabilityResponse> response(TutorCapability capability) {
        return ResponseEntity.ok(TutorCapabilityDto.TutorCapabilityResponse.from(capability));
    }
}
