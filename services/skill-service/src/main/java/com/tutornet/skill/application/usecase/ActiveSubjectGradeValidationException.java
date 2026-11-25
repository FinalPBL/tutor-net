package com.tutornet.skill.application.usecase;

public class ActiveSubjectGradeValidationException extends RuntimeException {
    public enum Reason {
        SUBJECT_NOT_FOUND,
        GRADE_NOT_FOUND,
        SUBJECT_NOT_ACTIVE,
        GRADE_NOT_ACTIVE
    }

    private final Reason reason;

    public ActiveSubjectGradeValidationException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
