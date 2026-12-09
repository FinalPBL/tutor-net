package com.tutornet.skill.adapter.in.web;

import com.tutornet.skill.adapter.in.web.dto.SkillDto;
import com.tutornet.skill.application.port.in.SkillServicePort;
import com.tutornet.skill.domain.Skill;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/skills")
public class SkillController {

    private final SkillServicePort skillService;

    public SkillController(SkillServicePort skillService) {
        this.skillService = skillService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SkillDto.SkillResponse> createSkill(@Valid @RequestBody SkillDto.CreateSkillRequest request) {
        Skill created = skillService.createSkill(request.name(), request.description(), request.subjectIds());
        return ResponseEntity.status(HttpStatus.CREATED).body(SkillDto.SkillResponse.from(created));
    }

    @RequestMapping(
            value = "/{id}",
            method = {RequestMethod.PUT, RequestMethod.PATCH})
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SkillDto.SkillResponse> updateSkill(
            @PathVariable UUID id, @Valid @RequestBody SkillDto.UpdateSkillRequest request) {
        Skill updated = skillService.updateSkill(
                id, request.name(), request.description(), request.subjectIds(), request.active());
        return ResponseEntity.ok(SkillDto.SkillResponse.from(updated));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SkillDto.SkillResponse> getSkillById(@PathVariable UUID id) {
        Skill skill = skillService.getSkillById(id);
        return ResponseEntity.ok(SkillDto.SkillResponse.from(skill));
    }

    @GetMapping
    public ResponseEntity<List<SkillDto.SkillResponse>> getSkills(
            @RequestParam(required = false) UUID subjectId,
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        List<Skill> skills;
        if (subjectId != null) {
            skills = skillService.getSkillsBySubject(subjectId, activeOnly, page, size);
        } else {
            skills = skillService.getSkills(activeOnly, page, size);
        }
        List<SkillDto.SkillResponse> responses =
                skills.stream().map(SkillDto.SkillResponse::from).toList();
        return ResponseEntity.ok(responses);
    }

    @PostMapping("/link-subject")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SkillDto.SkillResponse> linkSubject(@Valid @RequestBody SkillDto.LinkSubjectRequest request) {
        return ResponseEntity.ok(
                SkillDto.SkillResponse.from(skillService.linkSubject(request.skillId(), request.subjectId())));
    }

    @DeleteMapping("/subjects/{subjectId}/skills/{skillId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> unlinkSubject(@PathVariable UUID subjectId, @PathVariable UUID skillId) {
        skillService.unlinkSubject(skillId, subjectId);
        return ResponseEntity.noContent().build();
    }
}
