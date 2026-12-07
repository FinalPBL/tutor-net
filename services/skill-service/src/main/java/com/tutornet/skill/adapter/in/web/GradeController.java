package com.tutornet.skill.adapter.in.web;

import com.tutornet.skill.adapter.in.web.dto.GradeDto;
import com.tutornet.skill.application.port.in.GradeServicePort;
import com.tutornet.skill.domain.Grade;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/grades")
public class GradeController {

    private final GradeServicePort gradeService;

    public GradeController(GradeServicePort gradeService) {
        this.gradeService = gradeService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<GradeDto.GradeResponse> createGrade(@Valid @RequestBody GradeDto.CreateGradeRequest request) {
        Grade created = gradeService.createGrade(request.code(), request.name(), request.sortOrder());
        return ResponseEntity.status(HttpStatus.CREATED).body(GradeDto.GradeResponse.from(created));
    }

    @RequestMapping(
            value = "/{id}",
            method = {RequestMethod.PUT, RequestMethod.PATCH})
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<GradeDto.GradeResponse> updateGrade(
            @PathVariable UUID id, @Valid @RequestBody GradeDto.UpdateGradeRequest request) {
        Grade updated = gradeService.updateGrade(id, request.name(), request.sortOrder(), request.active());
        return ResponseEntity.ok(GradeDto.GradeResponse.from(updated));
    }

    @GetMapping("/{id}")
    public ResponseEntity<GradeDto.GradeResponse> getGradeById(@PathVariable UUID id) {
        Grade grade = gradeService.getGradeById(id);
        return ResponseEntity.ok(GradeDto.GradeResponse.from(grade));
    }

    @GetMapping
    public ResponseEntity<List<GradeDto.GradeResponse>> getGrades(
            @RequestParam(required = false, defaultValue = "false") boolean activeOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        List<Grade> grades = gradeService.getGrades(activeOnly, page, size);
        List<GradeDto.GradeResponse> responses =
                grades.stream().map(GradeDto.GradeResponse::from).toList();
        return ResponseEntity.ok(responses);
    }
}
