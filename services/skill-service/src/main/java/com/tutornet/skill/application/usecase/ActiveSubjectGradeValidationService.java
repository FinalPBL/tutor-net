package com.tutornet.skill.application.usecase;

import com.tutornet.skill.application.port.in.ActiveSubjectGradeValidationPort;
import com.tutornet.skill.application.port.out.GradeRepositoryPort;
import com.tutornet.skill.application.port.out.SubjectRepositoryPort;
import com.tutornet.skill.domain.EntityStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActiveSubjectGradeValidationService implements ActiveSubjectGradeValidationPort {
    private final SubjectRepositoryPort subjects;
    private final GradeRepositoryPort grades;

    public ActiveSubjectGradeValidationService(SubjectRepositoryPort subjects, GradeRepositoryPort grades) {
        this.subjects = subjects;
        this.grades = grades;
    }

    @Override
    @Transactional(readOnly = true)
    public void validate(java.util.UUID subjectId, java.util.UUID gradeId) {
        validate(subjectId, gradeId, () -> {});
    }

    @Override
    @Transactional(readOnly = true)
    public void validate(java.util.UUID subjectId, java.util.UUID gradeId, Runnable cancellationCheck) {
        cancellationCheck.run();
        var subject = subjects.findById(subjectId)
                .orElseThrow(() -> new ActiveSubjectGradeValidationException(
                        ActiveSubjectGradeValidationException.Reason.SUBJECT_NOT_FOUND));
        if (subject.getStatus() != EntityStatus.ACTIVE) {
            throw new ActiveSubjectGradeValidationException(
                    ActiveSubjectGradeValidationException.Reason.SUBJECT_NOT_ACTIVE);
        }
        cancellationCheck.run();
        var grade = grades.findById(gradeId)
                .orElseThrow(() -> new ActiveSubjectGradeValidationException(
                        ActiveSubjectGradeValidationException.Reason.GRADE_NOT_FOUND));
        if (grade.getStatus() != EntityStatus.ACTIVE) {
            throw new ActiveSubjectGradeValidationException(
                    ActiveSubjectGradeValidationException.Reason.GRADE_NOT_ACTIVE);
        }
        cancellationCheck.run();
    }
}
