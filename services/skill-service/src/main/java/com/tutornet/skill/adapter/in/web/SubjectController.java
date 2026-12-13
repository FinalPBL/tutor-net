package com.tutornet.skill.adapter.in.web;

import com.tutornet.skill.adapter.in.web.dto.SubjectDto;
import com.tutornet.skill.application.port.in.SubjectServicePort;
import com.tutornet.skill.domain.Subject;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/subjects")
public class SubjectController {

    private final SubjectServicePort subjectService;

    public SubjectController(SubjectServicePort subjectService) {
        this.subjectService = subjectService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SubjectDto.SubjectResponse> createSubject(
            @Valid @RequestBody SubjectDto.CreateSubjectRequest request) {
        Subject created = subjectService.createSubject(request.code(), request.name(), request.description());
        return ResponseEntity.status(HttpStatus.CREATED).body(SubjectDto.SubjectResponse.from(created));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<SubjectDto.SubjectResponse> updateSubject(
            @PathVariable UUID id, @Valid @RequestBody SubjectDto.UpdateSubjectRequest request) {
        Subject updated = subjectService.updateSubject(id, request.name(), request.description(), request.active());
        return ResponseEntity.ok(SubjectDto.SubjectResponse.from(updated));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SubjectDto.SubjectResponse> getSubjectById(@PathVariable UUID id) {
        Subject subject = subjectService.getSubjectById(id);
        return ResponseEntity.ok(SubjectDto.SubjectResponse.from(subject));
    }

    @GetMapping
    public ResponseEntity<List<SubjectDto.SubjectResponse>> getSubjects(
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        List<Subject> subjects = subjectService.getSubjects(activeOnly, page, size);
        List<SubjectDto.SubjectResponse> responses =
                subjects.stream().map(SubjectDto.SubjectResponse::from).toList();
        return ResponseEntity.ok(responses);
    }
}
