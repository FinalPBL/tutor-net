package com.tutornet.skill.domain;

public enum SkillRelationshipType {
    PREREQUISITE,
    SUBSKILL,
    RELATED;

    public boolean isHierarchical() {
        return this == PREREQUISITE || this == SUBSKILL;
    }
}
