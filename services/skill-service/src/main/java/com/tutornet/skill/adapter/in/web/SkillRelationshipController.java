package com.tutornet.skill.adapter.in.web;

import com.tutornet.skill.adapter.in.web.dto.SkillRelationshipDto;
import com.tutornet.skill.application.port.in.SkillRelationshipServicePort;
import com.tutornet.skill.domain.SkillRelationship;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/skills")
public class SkillRelationshipController {
    private final SkillRelationshipServicePort service;

    public SkillRelationshipController(SkillRelationshipServicePort service) {
        this.service = service;
    }

    @PostMapping("/relationships")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SkillRelationshipDto.Response> create(
            @Valid @RequestBody SkillRelationshipDto.CreateRequest request) {
        SkillRelationship created =
                service.create(request.sourceSkillId(), request.targetSkillId(), request.relationshipType());
        return ResponseEntity.status(HttpStatus.CREATED).body(SkillRelationshipDto.Response.from(created));
    }

    @GetMapping("/{skillId}/relationships")
    public ResponseEntity<List<SkillRelationshipDto.Response>> get(
            @PathVariable UUID skillId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(service.findForSkill(skillId, page, size).stream()
                .map(SkillRelationshipDto.Response::from)
                .toList());
    }
}
