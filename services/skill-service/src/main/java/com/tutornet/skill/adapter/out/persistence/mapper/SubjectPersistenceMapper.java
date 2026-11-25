package com.tutornet.skill.adapter.out.persistence.mapper;

import com.tutornet.skill.adapter.out.persistence.entity.SubjectJpaEntity;
import com.tutornet.skill.domain.Subject;

public final class SubjectPersistenceMapper {

    private SubjectPersistenceMapper() {}

    public static SubjectJpaEntity toJpaEntity(Subject domain) {
        if (domain == null) return null;
        return new SubjectJpaEntity(
                domain.getId(),
                domain.getCode(),
                domain.getName(),
                domain.getDescription(),
                domain.getStatus(),
                domain.getCreatedAt(),
                domain.getUpdatedAt());
    }

    public static Subject toDomain(SubjectJpaEntity entity) {
        if (entity == null) return null;
        return new Subject(
                entity.getId(),
                entity.getCode(),
                entity.getName(),
                entity.getDescription(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
