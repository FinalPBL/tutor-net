package com.tutornet.skill.adapter.out.persistence.mapper;

import com.tutornet.skill.adapter.out.persistence.entity.SkillJpaEntity;
import com.tutornet.skill.domain.Skill;

public final class SkillPersistenceMapper {

    private SkillPersistenceMapper() {}

    public static SkillJpaEntity toJpaEntity(Skill domain) {
        if (domain == null) return null;
        return new SkillJpaEntity(
                domain.getId(),
                domain.getName(),
                domain.getDescription(),
                domain.getStatus(),
                domain.getSubjectIds(),
                domain.getCreatedAt(),
                domain.getUpdatedAt());
    }

    public static Skill toDomain(SkillJpaEntity entity) {
        if (entity == null) return null;
        return new Skill(
                entity.getId(),
                entity.getName(),
                entity.getDescription(),
                entity.getStatus(),
                entity.getSubjectIds(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
