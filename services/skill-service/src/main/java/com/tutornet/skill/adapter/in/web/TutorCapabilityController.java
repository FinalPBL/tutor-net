package com.tutornet.skill.adapter.in.web;

import com.tutornet.skill.adapter.in.web.dto.TutorCapabilityDto;
import com.tutornet.skill.application.port.in.TutorCapabilityServicePort;
import com.tutornet.skill.domain.TeachingPair;
import com.tutornet.skill.domain.TutorCapability;
import jakarta.validation.Valid;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tutors")
public class TutorCapabilityController {

    private static final String OWN_CAPABILITY =
            "hasRole('ADMIN') or (hasRole('TUTOR') and #tutorUserId.toString() == authentication.name)";

    private final TutorCapabilityServicePort tutorCapabilityService;

    public TutorCapabilityController(TutorCapabilityServicePort tutorCapabilityService) {
        this.tutorCapabilityService = tutorCapabilityService;
    }

    // A tutor may change only their own capability; the JWT subject is the Identity user id.
    @PutMapping({"/{tutorUserId}/teaching-pairs", "/{tutorUserId}/capabilities"})
    @PreAuthorize(OWN_CAPABILITY)
    public ResponseEntity<TutorCapabilityDto.TutorCapabilityResponse> declareTeachingPairs(
            @PathVariable UUID tutorUserId,
            @Valid @RequestBody TutorCapabilityDto.DeclareTeachingPairsRequest request) {
        Set<TeachingPair> domainPairs = request.teachingPairs().stream()
                .map(TutorCapabilityDto.TeachingPairDto::toDomain)
                .collect(Collectors.toSet());

        TutorCapability capability = tutorCapabilityService.declareTeachingPairs(tutorUserId, domainPairs);
        return ResponseEntity.ok(TutorCapabilityDto.TutorCapabilityResponse.from(capability));
    }

    @PutMapping("/{tutorUserId}/skills")
    @PreAuthorize(OWN_CAPABILITY)
    public ResponseEntity<TutorCapabilityDto.TutorCapabilityResponse> declareSkills(
            @PathVariable UUID tutorUserId, @Valid @RequestBody TutorCapabilityDto.DeclareSkillsRequest request) {
        TutorCapability capability = tutorCapabilityService.declareSkills(tutorUserId, request.skillIds());
        return ResponseEntity.ok(TutorCapabilityDto.TutorCapabilityResponse.from(capability));
    }

    @GetMapping({"/{tutorUserId}/capability", "/{tutorUserId}/capabilities"})
    public ResponseEntity<TutorCapabilityDto.TutorCapabilityResponse> getCapability(@PathVariable UUID tutorUserId) {
        TutorCapability capability = tutorCapabilityService.getCapabilityByTutor(tutorUserId);
        return ResponseEntity.ok(TutorCapabilityDto.TutorCapabilityResponse.from(capability));
    }
}
