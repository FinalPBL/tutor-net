package com.tutornet.skill.application.port.in;

import java.util.UUID;

/** Validates the independent lifecycle state of a Subject and Grade reference. */
public interface ActiveSubjectGradeValidationPort {
    void validate(UUID subjectId, UUID gradeId);

    default void validate(UUID subjectId, UUID gradeId, Runnable cancellationCheck) {
        cancellationCheck.run();
        validate(subjectId, gradeId);
        cancellationCheck.run();
    }
}
