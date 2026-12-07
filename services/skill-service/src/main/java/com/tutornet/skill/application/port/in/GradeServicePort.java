package com.tutornet.skill.application.port.in;

import com.tutornet.skill.domain.Grade;
import java.util.List;
import java.util.UUID;

public interface GradeServicePort {

    Grade createGrade(String code, String name);

    Grade createGrade(String code, String name, Integer sortOrder);

    Grade updateGrade(UUID id, String name, Boolean active);

    Grade updateGrade(UUID id, String name, Integer sortOrder, Boolean active);

    Grade getGradeById(UUID id);

    default List<Grade> getGrades(boolean activeOnly) {
        return getGrades(activeOnly, 0, 20);
    }

    List<Grade> getGrades(boolean activeOnly, int page, int size);
}
