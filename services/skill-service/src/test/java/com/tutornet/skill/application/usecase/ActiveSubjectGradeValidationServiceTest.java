package com.tutornet.skill.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.skill.application.port.out.GradeRepositoryPort;
import com.tutornet.skill.application.port.out.SubjectRepositoryPort;
import com.tutornet.skill.application.usecase.ActiveSubjectGradeValidationException.Reason;
import com.tutornet.skill.domain.EntityStatus;
import com.tutornet.skill.domain.Grade;
import com.tutornet.skill.domain.Subject;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ActiveSubjectGradeValidationServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-11T00:00:00Z");

    @Mock
    private SubjectRepositoryPort subjects;

    @Mock
    private GradeRepositoryPort grades;

    @Test
    void validatesBothReferencesIndependentlyWhenActive() {
        UUID subjectId = UUID.randomUUID();
        UUID gradeId = UUID.randomUUID();
        when(subjects.findById(subjectId)).thenReturn(Optional.of(subject(subjectId, EntityStatus.ACTIVE)));
        when(grades.findById(gradeId)).thenReturn(Optional.of(grade(gradeId, EntityStatus.ACTIVE)));

        new ActiveSubjectGradeValidationService(subjects, grades).validate(subjectId, gradeId);

        verify(subjects).findById(subjectId);
        verify(grades).findById(gradeId);
    }

    @Test
    void rejectsInactiveSubjectBeforeSuccessfulValidation() {
        UUID subjectId = UUID.randomUUID();
        UUID gradeId = UUID.randomUUID();
        when(subjects.findById(subjectId)).thenReturn(Optional.of(subject(subjectId, EntityStatus.DEPRECATED)));

        assertThatThrownBy(() -> new ActiveSubjectGradeValidationService(subjects, grades).validate(subjectId, gradeId))
                .isInstanceOf(ActiveSubjectGradeValidationException.class)
                .extracting(throwable -> ((ActiveSubjectGradeValidationException) throwable).reason())
                .isEqualTo(Reason.SUBJECT_NOT_ACTIVE);
    }

    @Test
    void rejectsMissingGrade() {
        UUID subjectId = UUID.randomUUID();
        UUID gradeId = UUID.randomUUID();
        when(subjects.findById(subjectId)).thenReturn(Optional.of(subject(subjectId, EntityStatus.ACTIVE)));
        when(grades.findById(gradeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new ActiveSubjectGradeValidationService(subjects, grades).validate(subjectId, gradeId))
                .isInstanceOf(ActiveSubjectGradeValidationException.class)
                .extracting(throwable -> ((ActiveSubjectGradeValidationException) throwable).reason())
                .isEqualTo(Reason.GRADE_NOT_FOUND);
    }

    @Test
    void rejectsMissingSubjectWithoutCheckingGrade() {
        UUID subjectId = UUID.randomUUID();
        UUID gradeId = UUID.randomUUID();
        when(subjects.findById(subjectId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new ActiveSubjectGradeValidationService(subjects, grades).validate(subjectId, gradeId))
                .isInstanceOf(ActiveSubjectGradeValidationException.class)
                .extracting(throwable -> ((ActiveSubjectGradeValidationException) throwable).reason())
                .isEqualTo(Reason.SUBJECT_NOT_FOUND);
    }

    @Test
    void rejectsInactiveGrade() {
        UUID subjectId = UUID.randomUUID();
        UUID gradeId = UUID.randomUUID();
        when(subjects.findById(subjectId)).thenReturn(Optional.of(subject(subjectId, EntityStatus.ACTIVE)));
        when(grades.findById(gradeId)).thenReturn(Optional.of(grade(gradeId, EntityStatus.INACTIVE)));

        assertThatThrownBy(() -> new ActiveSubjectGradeValidationService(subjects, grades).validate(subjectId, gradeId))
                .isInstanceOf(ActiveSubjectGradeValidationException.class)
                .extracting(throwable -> ((ActiveSubjectGradeValidationException) throwable).reason())
                .isEqualTo(Reason.GRADE_NOT_ACTIVE);
    }

    private static Subject subject(UUID id, EntityStatus status) {
        return new Subject(id, "MATH", "Mathematics", null, status, NOW, NOW);
    }

    private static Grade grade(UUID id, EntityStatus status) {
        return new Grade(id, "G10", "Grade 10", status, NOW, NOW);
    }
}
