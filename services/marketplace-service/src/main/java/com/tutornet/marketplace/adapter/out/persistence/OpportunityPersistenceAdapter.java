package com.tutornet.marketplace.adapter.out.persistence;

import com.tutornet.marketplace.adapter.out.persistence.entity.OpportunityJpaEntity;
import com.tutornet.marketplace.adapter.out.persistence.entity.TimePreferenceJpaEntity;
import com.tutornet.marketplace.adapter.out.persistence.repository.OpportunitySpringDataRepository;
import com.tutornet.marketplace.application.port.out.OpportunityRepositoryPort;
import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.TimePreference;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import com.tutornet.marketplace.platform.id.IdGenerator;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
public class OpportunityPersistenceAdapter implements OpportunityRepositoryPort {

    private final OpportunitySpringDataRepository repository;
    private final IdGenerator ids;

    public OpportunityPersistenceAdapter(OpportunitySpringDataRepository repository, IdGenerator ids) {
        this.repository = repository;
        this.ids = ids;
    }

    @Override
    public TutoringOpportunity save(TutoringOpportunity opportunity) {
        // Existing rows are updated only after the use case has locked the aggregate and validated ownership/state.
        OpportunityJpaEntity existing = repository.findById(opportunity.id()).orElse(null);
        if (existing != null) {
            OpportunityDetails d = opportunity.details();
            existing.subjectId = d.subjectId();
            existing.gradeId = d.gradeId();
            existing.title = d.title();
            existing.description = d.description();
            existing.teachingMode = d.teachingMode();
            existing.province = d.province();
            existing.district = d.district();
            existing.onlinePlatform = d.onlinePlatform();
            existing.sessionsPerWeek = d.sessionsPerWeek();
            existing.tutorRequirements = d.tutorRequirements();
            existing.feeAmount = d.feeAmount();
            existing.feeUnit = d.feeUnit();
            existing.feeNegotiable = d.feeNegotiable();
            existing.expectedStartDate = d.expectedStartDate();
            existing.status = opportunity.status();
            existing.updatedAt = opportunity.updatedAt();
            Set<TimePreferenceKey> desiredKeys = d.timePreferences().stream()
                    .map(OpportunityPersistenceAdapter::key)
                    .collect(Collectors.toSet());
            existing.timePreferences.removeIf(child -> !desiredKeys.contains(key(child)));
            Set<TimePreferenceKey> existingKeys = new HashSet<>();
            existing.timePreferences.forEach(child -> existingKeys.add(key(child)));
            for (TimePreference p : d.timePreferences()) {
                if (existingKeys.add(key(p))) {
                    existing.timePreferences.add(new TimePreferenceJpaEntity(
                            ids.nextId(), p.dayOfWeek(), p.startTime(), p.endTime(), opportunity.updatedAt()));
                }
            }
            return opportunity;
        }
        return toDomain(repository.saveAndFlush(toNewEntity(opportunity)));
    }

    @Override
    public Optional<TutoringOpportunity> findById(UUID id) {
        return repository.findById(id).map(OpportunityPersistenceAdapter::toDomain);
    }

    @Override
    public Optional<TutoringOpportunity> findByIdForUpdate(UUID id) {
        return repository.findByIdForUpdate(id).map(OpportunityPersistenceAdapter::toDomain);
    }

    @Override
    public List<TutoringOpportunity> findOpen(int page, int size, UUID subjectId, UUID gradeId) {
        return repository
                .findOpen(TutoringOpportunity.Status.OPEN, subjectId, gradeId, PageRequest.of(page, size))
                .stream()
                .map(OpportunityPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public long countOpen(UUID subjectId, UUID gradeId) {
        return repository.countOpen(TutoringOpportunity.Status.OPEN, subjectId, gradeId);
    }

    @Override
    public List<TutoringOpportunity> findByLearner(UUID learnerUserId) {
        return repository.findByLearnerUserIdOrderByCreatedAtDesc(learnerUserId).stream()
                .map(OpportunityPersistenceAdapter::toDomain)
                .toList();
    }

    private OpportunityJpaEntity toNewEntity(TutoringOpportunity o) {
        OpportunityDetails d = o.details();
        OpportunityJpaEntity e = new OpportunityJpaEntity(o.id());
        e.learnerUserId = o.learnerUserId();
        e.subjectId = d.subjectId();
        e.gradeId = d.gradeId();
        e.title = d.title();
        e.description = d.description();
        e.teachingMode = d.teachingMode();
        e.province = d.province();
        e.district = d.district();
        e.onlinePlatform = d.onlinePlatform();
        e.sessionsPerWeek = d.sessionsPerWeek();
        e.tutorRequirements = d.tutorRequirements();
        e.feeAmount = d.feeAmount();
        e.feeUnit = d.feeUnit();
        e.feeNegotiable = d.feeNegotiable();
        e.expectedStartDate = d.expectedStartDate();
        e.status = o.status();
        e.createdAt = o.createdAt();
        e.updatedAt = o.updatedAt();
        for (TimePreference p : d.timePreferences()) {
            e.timePreferences.add(new TimePreferenceJpaEntity(
                    ids.nextId(), p.dayOfWeek(), p.startTime(), p.endTime(), o.createdAt()));
        }
        return e;
    }

    private static TutoringOpportunity toDomain(OpportunityJpaEntity e) {
        OpportunityDetails details = new OpportunityDetails(
                e.subjectId,
                e.gradeId,
                e.title,
                e.description,
                e.teachingMode,
                e.province,
                e.district,
                e.onlinePlatform,
                e.sessionsPerWeek,
                e.tutorRequirements,
                e.feeAmount,
                e.feeUnit,
                e.feeNegotiable,
                e.expectedStartDate,
                e.timePreferences.stream()
                        .map(p -> new TimePreference(p.dayOfWeek, p.startTime, p.endTime))
                        .collect(Collectors.toSet()));
        return new TutoringOpportunity(e.id, e.learnerUserId, details, e.status, e.createdAt, e.updatedAt);
    }

    private static TimePreferenceKey key(TimePreference preference) {
        return new TimePreferenceKey(preference.dayOfWeek(), preference.startTime(), preference.endTime());
    }

    private static TimePreferenceKey key(TimePreferenceJpaEntity preference) {
        return new TimePreferenceKey(preference.dayOfWeek, preference.startTime, preference.endTime);
    }

    private record TimePreferenceKey(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime) {}
}
