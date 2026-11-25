package com.tutornet.skill.adapter.in.web.dto;

import com.tutornet.skill.domain.Subject;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class SubjectDto {

    private SubjectDto() {}

    public record CreateSubjectRequest(
            @NotBlank(message = "code is required")
            @Size(min = 2, max = 64, message = "code must be between 2 and 64 characters")
            String code,

            @NotBlank(message = "name is required")
            @Size(min = 2, max = 150, message = "name must be between 2 and 150 characters")
            String name,

            String description) {}

    public record UpdateSubjectRequest(
            @Size(min = 2, max = 150, message = "name must be between 2 and 150 characters")
            String name,

            String description,

            Boolean active) {}

    public record SubjectResponse(
            UUID id,
            String code,
            String name,
            String description,
            String status,
            Instant createdAt,
            Instant updatedAt) {
        public static SubjectResponse from(Subject subject) {
            return new SubjectResponse(
                    subject.getId(),
                    subject.getCode(),
                    subject.getName(),
                    subject.getDescription(),
                    subject.getStatus().name(),
                    subject.getCreatedAt(),
                    subject.getUpdatedAt());
        }
    }
}
