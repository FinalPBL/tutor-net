package com.tutornet.skill.adapter.in.web.dto;

import com.tutornet.skill.domain.Grade;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class GradeDto {

    private GradeDto() {}

    public record CreateGradeRequest(
            @NotBlank(message = "code is required")
            @Size(min = 2, max = 64, message = "code must be between 2 and 64 characters")
            String code,

            @NotBlank(message = "name is required")
            @Size(min = 1, max = 100, message = "name must be between 1 and 100 characters")
            String name,

            Integer sortOrder) {}

    public record UpdateGradeRequest(
            @Size(min = 1, max = 100, message = "name must be between 1 and 100 characters")
            String name,

            Integer sortOrder,

            Boolean active) {}

    public record GradeResponse(
            UUID id, String code, String name, int sortOrder, String status, Instant createdAt, Instant updatedAt) {
        public static GradeResponse from(Grade grade) {
            return new GradeResponse(
                    grade.getId(),
                    grade.getCode(),
                    grade.getName(),
                    grade.getSortOrder(),
                    grade.getStatus().name(),
                    grade.getCreatedAt(),
                    grade.getUpdatedAt());
        }
    }
}
