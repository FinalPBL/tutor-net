package com.tutornet.skill.adapter.out.messaging;

import com.tutornet.skill.application.port.out.SkillEventPublisher;
import com.tutornet.skill.application.port.out.GradeRepositoryPort;
import com.tutornet.skill.application.port.out.SkillRepositoryPort;
import com.tutornet.skill.application.port.out.SubjectRepositoryPort;
import com.tutornet.skill.domain.EntityStatus;
import com.tutornet.skill.adapter.out.persistence.entity.SearchTutorRevisionEntity;
import com.tutornet.skill.adapter.out.persistence.repository.SearchTutorRevisionRepository;
import com.tutornet.skill.domain.TutorCapability;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import com.tutornet.skill.platform.messaging.EventEnvelopeFactory;
import com.tutornet.skill.platform.persistence.outbox.OutboxService;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "platform.messaging.outbox", name = "enabled", havingValue = "true")
public class SkillOutboxEventPublisher implements SkillEventPublisher {
    private final OutboxService outbox;
    private final EventEnvelopeFactory envelopes;
    private final SearchTutorRevisionRepository revisions;
    private final SubjectRepositoryPort subjects;
    private final GradeRepositoryPort grades;
    private final SkillRepositoryPort skills;

    public SkillOutboxEventPublisher(
            OutboxService outbox,
            EventEnvelopeFactory envelopes,
            SearchTutorRevisionRepository revisions,
            SubjectRepositoryPort subjects,
            GradeRepositoryPort grades,
            SkillRepositoryPort skills) {
        this.outbox = outbox;
        this.envelopes = envelopes;
        this.revisions = revisions;
        this.subjects = subjects;
        this.grades = grades;
        this.skills = skills;
    }

    @Override
    public void publish(String eventType, String key, Map<String, Object> payload) {
        outbox.enqueue("skill.events", key, envelopes.create(eventType, 1, null, payload));
    }

    @Override
    public void publishSearchSnapshot(TutorCapability capability) {
        var revision = revisions.findForUpdateByTutorUserId(capability.getTutorUserId())
                .orElseGet(() -> new SearchTutorRevisionEntity(capability.getTutorUserId()));
        long next = revision.nextRevision();
        revisions.saveAndFlush(revision);
        var pairs = new ArrayList<Map<String, Object>>();
        capability.getTeachingPairs().stream()
                .filter(pair -> subjects.findById(pair.getSubjectId()).map(s -> s.getStatus() == EntityStatus.ACTIVE).orElse(false))
                .filter(pair -> grades.findById(pair.getGradeId()).map(g -> g.getStatus() == EntityStatus.ACTIVE).orElse(false))
                .sorted(Comparator.comparing((com.tutornet.skill.domain.TeachingPair p) -> p.getSubjectId().toString())
                        .thenComparing(p -> p.getGradeId().toString()))
                .forEach(pair -> pairs.add(Map.of(
                        "subjectId", pair.getSubjectId(), "gradeIds", List.of(pair.getGradeId()))));
        var skillIds = capability.getSkillIds().stream()
                .filter(id -> skills.findById(id).map(s -> s.getStatus() == EntityStatus.ACTIVE).orElse(false))
                .sorted()
                .toList();
        outbox.enqueue("search.skills.v1", capability.getTutorUserId().toString(), envelopes.create(
                "search.skills.snapshot", 1, null, Map.of(
                        "id", capability.getTutorUserId(),
                        "revision", next,
                        "snapshot", Map.of("capabilities", pairs, "skillIds", skillIds))));
    }
}
