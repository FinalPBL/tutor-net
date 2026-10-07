package com.tutornet.skill.application.port.in;

import com.tutornet.skill.domain.Grade;
import java.util.List;
import java.util.UUID;

public interface GradeServicePort {

    Grade createGrade(String code, String name);

    Grade updateGrade(UUID id, String name, Boolean active);

    Grade getGradeById(UUID id);

    List<Grade> getGrades(boolean activeOnly);
}
