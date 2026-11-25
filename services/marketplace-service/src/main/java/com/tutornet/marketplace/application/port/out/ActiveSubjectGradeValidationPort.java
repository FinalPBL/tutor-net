package com.tutornet.marketplace.application.port.out;

import java.util.UUID;

/** Authoritative Skill validation required before persisting an opportunity. */
public interface ActiveSubjectGradeValidationPort {
    void validate(UUID subjectId, UUID gradeId);
}
