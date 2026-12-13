package com.tutornet.skill.application.port.in;

import com.tutornet.skill.domain.Subject;
import java.util.List;
import java.util.UUID;

public interface SubjectServicePort {

    Subject createSubject(String code, String name, String description);

    Subject updateSubject(UUID id, String name, String description, Boolean active);

    Subject getSubjectById(UUID id);

    List<Subject> getSubjects(boolean activeOnly);

    List<Subject> getSubjects(boolean activeOnly, int page, int size);
}
