package com.tutornet.skill.adapter.out.persistence.mapper;

import com.tutornet.skill.adapter.out.persistence.entity.GradeJpaEntity;
import com.tutornet.skill.domain.Grade;

public final class GradePersistenceMapper {

    private GradePersistenceMapper() {}

    public static GradeJpaEntity toJpaEntity(Grade domain) {
        if (domain == null) return null;
        return new GradeJpaEntity(
                domain.getId(),
                domain.getCode(),
                domain.getName(),
                domain.getSortOrder(),
                domain.getStatus(),
                domain.getCreatedAt(),
                domain.getUpdatedAt());
    }

    public static Grade toDomain(GradeJpaEntity entity) {
        if (entity == null) return null;
        return new Grade(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getSortOrder(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
