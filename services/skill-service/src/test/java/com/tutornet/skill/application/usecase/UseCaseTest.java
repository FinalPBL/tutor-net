package com.tutornet.skill.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.tutornet.skill.application.ConflictException;
import com.tutornet.skill.application.port.in.TutorCapabilityServicePort.WriteActor;
import com.tutornet.skill.application.port.in.TutorCapabilityServicePort.WriteDeniedException;
import com.tutornet.skill.application.port.out.GradeRepositoryPort;
import com.tutornet.skill.application.port.out.SkillRepositoryPort;
import com.tutornet.skill.application.port.out.SubjectRepositoryPort;
import com.tutornet.skill.application.port.out.TutorCapabilityRepositoryPort;
import com.tutornet.skill.domain.*;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("Application Use Cases Unit Tests")
class UseCaseTest {

    private final Instant now = Instant.parse("2026-10-07T12:00:00Z");
    private final Clock clock = Clock.fixed(now, ZoneOffset.UTC);

    @Mock
    private SubjectRepositoryPort subjectRepository;

    @Mock
    private GradeRepositoryPort gradeRepository;

    @Mock
    private SkillRepositoryPort skillRepository;

    @Mock
    private TutorCapabilityRepositoryPort capabilityRepository;

    private SubjectService subjectService;
    private GradeService gradeService;
    private SkillService skillService;
    private TutorCapabilityService capabilityService;

    @BeforeEach
    void setUp() {
        subjectService = new SubjectService(subjectRepository, clock);
        gradeService = new GradeService(gradeRepository, clock);
        skillService = new SkillService(skillRepository, subjectRepository, clock);
        capabilityService = new TutorCapabilityService(
                capabilityRepository, subjectRepository, gradeRepository, skillRepository, clock);
    }

    @Test
    @DisplayName("SubjectService creates subject successfully")
    void createSubject() {
        when(subjectRepository.existsByCode("MATH")).thenReturn(false);
        when(subjectRepository.save(any(Subject.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Subject created = subjectService.createSubject("MATH", "Mathematics", "High school math");

        assertThat(created.getCode()).isEqualTo("MATH");
        assertThat(created.getName()).isEqualTo("Mathematics");
        verify(subjectRepository).save(any(Subject.class));
    }

    @Test
    @DisplayName("SubjectService create duplicate code throws exception")
    void createSubjectDuplicateCode() {
        when(subjectRepository.existsByCode("MATH")).thenReturn(true);

        assertThatThrownBy(() -> subjectService.createSubject("MATH", "Math", null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    @DisplayName("GradeService create duplicate code throws conflict")
    void createGradeDuplicateCode() {
        when(gradeRepository.existsByCode("G10")).thenReturn(true);

        assertThatThrownBy(() -> gradeService.createGrade("G10", "Grade 10"))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    @DisplayName("GradeService creates grade successfully")
    void createGrade() {
        when(gradeRepository.existsByCode("GRADE_10")).thenReturn(false);
        when(gradeRepository.save(any(Grade.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Grade created = gradeService.createGrade("GRADE_10", "Grade 10");

        assertThat(created.getCode()).isEqualTo("GRADE_10");
        verify(gradeRepository).save(any(Grade.class));
    }

    @Test
    @DisplayName("SkillService creates skill when subjects exist")
    void createSkillSuccess() {
        UUID subjectId = UUID.randomUUID();
        Subject subject = Subject.create(subjectId, "MATH", "Mathematics", null, now);
        when(subjectRepository.findById(subjectId)).thenReturn(Optional.of(subject));
        when(skillRepository.save(any(Skill.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Skill skill = skillService.createSkill("Calculus", "Derivatives & integrals", Set.of(subjectId));

        assertThat(skill.getName()).isEqualTo("Calculus");
        assertThat(skill.getSubjectIds()).containsExactly(subjectId);
        verify(skillRepository).save(any(Skill.class));
    }

    @Test
    @DisplayName("SkillService create skill throws when subject does not exist")
    void createSkillSubjectNotFound() {
        UUID subjectId = UUID.randomUUID();
        when(subjectRepository.findById(subjectId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> skillService.createSkill("Calculus", null, Set.of(subjectId)))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("Subject not found");
    }

    @Test
    @DisplayName("TutorCapabilityService declares teaching pairs successfully")
    void declareTeachingPairs() {
        UUID tutorId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        UUID gradeId = UUID.randomUUID();

        when(subjectRepository.findById(subjectId))
                .thenReturn(Optional.of(Subject.create(subjectId, "MATH", "Math", null, now)));
        when(gradeRepository.findById(gradeId)).thenReturn(Optional.of(Grade.create(gradeId, "G10", "Grade 10", now)));
        when(capabilityRepository.findByTutorUserId(tutorId)).thenReturn(Optional.empty());
        when(capabilityRepository.save(any(TutorCapability.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TeachingPair pair = TeachingPair.of(subjectId, gradeId);
        TutorCapability capability = capabilityService.declareTeachingPairs(tutor(tutorId), tutorId, Set.of(pair));

        assertThat(capability.getTutorUserId()).isEqualTo(tutorId);
        assertThat(capability.getTeachingPairs()).containsExactly(pair);
        verify(capabilityRepository).save(any(TutorCapability.class));
    }

    @Test
    @DisplayName("TutorCapabilityService declares skills successfully")
    void declareSkills() {
        UUID tutorId = UUID.randomUUID();
        UUID skillId = UUID.randomUUID();

        when(skillRepository.findById(skillId))
                .thenReturn(Optional.of(Skill.create(skillId, "Calculus", null, Set.of(), now)));
        when(capabilityRepository.findByTutorUserId(tutorId)).thenReturn(Optional.empty());
        when(capabilityRepository.save(any(TutorCapability.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TutorCapability capability = capabilityService.declareSkills(tutor(tutorId), tutorId, Set.of(skillId));

        assertThat(capability.getTutorUserId()).isEqualTo(tutorId);
        assertThat(capability.getSkillIds()).containsExactly(skillId);
        verify(capabilityRepository).save(any(TutorCapability.class));
    }

    @Test
    @DisplayName("TutorCapabilityService rejects an inactive subject")
    void declareTeachingPairsRejectsInactiveSubject() {
        UUID tutorId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        Subject subject = Subject.create(subjectId, "MATH", "Math", null, now);
        subject.deactivate(now);
        when(subjectRepository.findById(subjectId)).thenReturn(Optional.of(subject));

        assertThatThrownBy(() -> capabilityService.declareTeachingPairs(
                        tutor(tutorId), tutorId, Set.of(TeachingPair.of(subjectId, UUID.randomUUID()))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Subject is not active");
        verify(capabilityRepository, never()).save(any());
    }

    @Test
    @DisplayName("TutorCapabilityService rejects an inactive grade")
    void declareTeachingPairsRejectsInactiveGrade() {
        UUID tutorId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        UUID gradeId = UUID.randomUUID();
        Grade grade = Grade.create(gradeId, "G10", "Grade 10", now);
        grade.deactivate(now);
        when(subjectRepository.findById(subjectId))
                .thenReturn(Optional.of(Subject.create(subjectId, "MATH", "Math", null, now)));
        when(gradeRepository.findById(gradeId)).thenReturn(Optional.of(grade));

        assertThatThrownBy(() -> capabilityService.declareTeachingPairs(
                        tutor(tutorId), tutorId, Set.of(TeachingPair.of(subjectId, gradeId))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Grade is not active");
        verify(capabilityRepository, never()).save(any());
    }

    @Test
    @DisplayName("TutorCapabilityService rejects an inactive skill")
    void declareSkillsRejectsInactiveSkill() {
        UUID tutorId = UUID.randomUUID();
        UUID skillId = UUID.randomUUID();
        Skill skill = Skill.create(skillId, "Calculus", null, Set.of(), now);
        skill.deactivate(now);
        when(skillRepository.findById(skillId)).thenReturn(Optional.of(skill));

        assertThatThrownBy(() -> capabilityService.declareSkills(tutor(tutorId), tutorId, Set.of(skillId)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Skill is not active");
        verify(capabilityRepository, never()).save(any());
    }

    @Test
    void deniedWritesDoNotTouchCatalogOrCapabilityStorage() {
        UUID target = UUID.randomUUID();
        var admin = new WriteActor(UUID.randomUUID().toString(), Set.of("ROLE_ADMIN"));
        var learner = new WriteActor(target.toString(), Set.of("ROLE_LEARNER"));
        var otherTutor = tutor(UUID.randomUUID());

        assertThatThrownBy(() -> capabilityService.declareTeachingPairs(otherTutor, target, Set.of()))
                .isInstanceOf(WriteDeniedException.class);
        assertThatThrownBy(() -> capabilityService.declareSkills(learner, target, Set.of(UUID.randomUUID())))
                .isInstanceOf(WriteDeniedException.class);
        assertThatThrownBy(() -> capabilityService.declareSkills(admin, target, Set.of()))
                .isInstanceOf(WriteDeniedException.class);
        assertThatThrownBy(() -> capabilityService.declareTeachingPairs(null, target, Set.of()))
                .isInstanceOf(WriteDeniedException.class);
        assertThatThrownBy(() -> capabilityService.adminDeclareSkills(tutor(target), target, Set.of()))
                .isInstanceOf(WriteDeniedException.class);
        verifyNoInteractions(capabilityRepository, subjectRepository, gradeRepository, skillRepository);
    }

    @Test
    void explicitAdminWritesSaveTheTargetTutorsAggregate() {
        UUID target = UUID.randomUUID();
        var admin = new WriteActor(UUID.randomUUID().toString(), Set.of("ROLE_ADMIN"));
        when(capabilityRepository.save(any(TutorCapability.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(capabilityService
                        .adminDeclareTeachingPairs(admin, target, Set.of())
                        .getTutorUserId())
                .isEqualTo(target);
        assertThat(capabilityService.adminDeclareSkills(admin, target, Set.of()).getTutorUserId())
                .isEqualTo(target);
    }

    private static WriteActor tutor(UUID tutorId) {
        return new WriteActor(tutorId.toString(), Set.of("ROLE_TUTOR"));
    }
}
