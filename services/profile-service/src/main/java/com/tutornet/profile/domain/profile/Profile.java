package com.tutornet.profile.domain.profile;

import com.tutornet.profile.domain.shared.DomainException;
import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.domain.shared.Values;
import com.tutornet.profile.domain.shared.Values.*;
import java.time.*;
import java.util.*;

/**
 * Consistency boundary for profile data and Tutor verification. Collections are immutable
 * snapshots.
 */
public final class Profile {
    public record Learner(UUID id, String currentGrade, Instant createdAt, Instant updatedAt) {}

    public record Tutor(
            UUID id,
            Integer experienceYears,
            TeachingMode teachingMode,
            VerificationStatus verificationStatus,
            boolean application,
            Instant createdAt,
            Instant updatedAt) {}

    public record Education(
            UUID id,
            String institutionName,
            String degree,
            String fieldOfStudy,
            YearRange years,
            String description,
            Instant createdAt,
            Instant updatedAt) {
        public Education {
            institutionName = Values.text(institutionName, "institutionName", 255, true);
            degree = Values.text(degree, "degree", 150, false);
            fieldOfStudy = Values.text(fieldOfStudy, "fieldOfStudy", 255, false);
            description = Values.text(description, "description", Integer.MAX_VALUE, false);
            Objects.requireNonNull(years);
        }
    }

    public record Experience(
            UUID id,
            String title,
            String organization,
            DateRange dates,
            String description,
            Instant createdAt,
            Instant updatedAt) {
        public Experience {
            title = Values.text(title, "title", 255, false);
            organization = Values.text(organization, "organization", 255, false);
            description = Values.text(description, "description", Integer.MAX_VALUE, false);
            Objects.requireNonNull(dates);
        }
    }

    public record Rate(UUID id, BillingUnit billingUnit, VndAmount amount, Instant createdAt, Instant updatedAt) {}

    public record Area(UUID locationId, Instant createdAt) {}

    public record State(
            UUID id,
            UUID userId,
            String fullName,
            String bio,
            UUID locationId,
            String avatarObjectKey,
            Instant createdAt,
            Instant updatedAt,
            Learner learner,
            Tutor tutor,
            List<Education> educations,
            List<Experience> experiences,
            List<Rate> rates,
            List<Area> areas) {
        public State {
            educations = List.copyOf(educations);
            experiences = List.copyOf(experiences);
            rates = List.copyOf(rates);
            areas = List.copyOf(areas);
        }
    }

    private final java.util.function.Supplier<UUID> ids;
    private final State original;
    private String name, bio, avatar;
    private UUID location;
    private Instant updated;
    private Learner learner;
    private Tutor tutor;
    private final List<Education> educations;
    private final List<Experience> experiences;
    private final List<Rate> rates;
    private final List<Area> areas;
    private final List<ProfileChanged> events = new ArrayList<>();

    private Profile(State s, java.util.function.Supplier<UUID> ids) {
        this.ids = ids;
        original = s;
        name = s.fullName();
        bio = s.bio();
        avatar = s.avatarObjectKey();
        location = s.locationId();
        updated = s.updatedAt();
        learner = s.learner();
        tutor = s.tutor();
        educations = new ArrayList<>(s.educations());
        experiences = new ArrayList<>(s.experiences());
        rates = new ArrayList<>(s.rates());
        areas = new ArrayList<>(s.areas());
    }

    public static Profile restore(State s, java.util.function.Supplier<UUID> ids) {
        return new Profile(s, ids);
    }

    public static Profile provision(
            UUID id, UUID user, String name, Instant now, java.util.function.Supplier<UUID> ids) {
        var p = new Profile(
                new State(
                        id,
                        user,
                        name == null ? null : new FullName(name).value(),
                        null,
                        null,
                        null,
                        now,
                        now,
                        null,
                        null,
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of()),
                ids);
        p.changed(ProfileChanged.Kind.PROFILE);
        return p;
    }

    public State original() {
        return original;
    }

    public State snapshot() {
        return new State(
                original.id(),
                original.userId(),
                name,
                bio,
                location,
                avatar,
                original.createdAt(),
                updated,
                learner,
                tutor,
                educations,
                experiences,
                rates,
                areas);
    }

    public List<ProfileChanged> events() {
        return List.copyOf(events);
    }

    public void changed(ProfileChanged.Kind kind) {
        String avatarUrl = avatar == null ? null : "/api/v1/profiles/" + original.userId() + "/avatar";
        var e = new ProfileChanged(original.userId(), kind, name, avatarUrl, updated);
        if (!events.contains(e)) events.add(e);
    }

    public void rename(String v, Instant now) {
        v = new FullName(v).value();
        if (!Objects.equals(name, v)) resetTutor(now);
        name = v;
    }

    public void biography(String v) {
        bio = Values.text(v, "bio", Integer.MAX_VALUE, false);
    }

    public void locate(UUID v) {
        location = v;
    }

    public void touch(Instant now) {
        updated = now;
    }

    public Tutor requireTutor() {
        if (tutor == null) throw new DomainException("TUTOR_NOT_READY", "Create the Tutor extension first", null);
        return tutor;
    }

    public void learner(String grade, Instant now) {
        grade = Values.text(grade, "currentGrade", 50, false);
        learner = new Learner(
                learner == null ? ids.get() : learner.id(), grade, learner == null ? now : learner.createdAt(), now);
    }

    public void tutor(Integer years, TeachingMode mode, Instant now) {
        tutor(years, mode, false, now);
    }

    public void tutor(Integer years, TeachingMode mode, boolean application, Instant now) {
        new ExperienceYears(years);
        if (mode == null) throw DomainException.invalid("teachingMode", "Required");
        if (tutor != null) requireEditableTutor();
        boolean explicitSubmission = tutor == null ? application : tutor.application();
        if (tutor != null && !Objects.equals(tutor.experienceYears(), years)) resetTutor(now);
        var status = tutor != null
                ? tutor.verificationStatus()
                : explicitSubmission ? VerificationStatus.DRAFT : VerificationStatus.PENDING;
        tutor = new Tutor(
                tutor == null ? ids.get() : tutor.id(),
                years,
                mode,
                status,
                explicitSubmission,
                tutor == null ? now : tutor.createdAt(),
                now);
    }

    public void resetTutor(Instant now) {
        if (tutor != null && !tutor.application()) {
            setTutorStatus(VerificationStatus.PENDING, now);
        }
    }

    public Tutor requireEditableTutor() {
        var current = requireTutor();
        if (current.application() && current.verificationStatus() == VerificationStatus.PENDING) {
            throw DomainException.state("Submitted Tutor applications cannot be edited during review");
        }
        return current;
    }

    public void decide(VerificationStatus status, Instant now) {
        setTutorStatus(requireTutor().verificationStatus().decide(status), now);
        touch(now);
        changed(ProfileChanged.Kind.PROFILE);
    }

    public void resubmit(Instant now) {
        var current = requireTutor();
        if (!current.application() || current.verificationStatus() != VerificationStatus.DRAFT) {
            current.verificationStatus().resubmit();
        }
        if (current.application()) Values.text(name, "fullName", 150, true);
        setTutorStatus(VerificationStatus.PENDING, now);
        touch(now);
        changed(ProfileChanged.Kind.PROFILE);
    }

    private void setTutorStatus(VerificationStatus status, Instant now) {
        tutor = new Tutor(
                tutor.id(),
                tutor.experienceYears(),
                tutor.teachingMode(),
                status,
                tutor.application(),
                tutor.createdAt(),
                now);
    }

    public Education education(UUID id) {
        return educations.stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow(DomainException::missing);
    }

    public Experience experience(UUID id) {
        requireTutor();
        return experiences.stream().filter(e -> e.id().equals(id)).findFirst().orElseThrow(DomainException::missing);
    }

    public void education(Education e, Instant now) {
        educations.removeIf(x -> x.id().equals(e.id()));
        educations.add(e);
        resetTutor(now);
        changed(ProfileChanged.Kind.PROFILE);
    }

    public void experience(Experience e, Instant now) {
        requireEditableTutor();
        experiences.removeIf(x -> x.id().equals(e.id()));
        experiences.add(e);
        resetTutor(now);
        changed(ProfileChanged.Kind.PROFILE);
    }

    public void removeEducation(UUID id, Instant now) {
        education(id);
        educations.removeIf(e -> e.id().equals(id));
        resetTutor(now);
        changed(ProfileChanged.Kind.PROFILE);
    }

    public void removeExperience(UUID id, Instant now) {
        requireEditableTutor();
        experience(id);
        experiences.removeIf(e -> e.id().equals(id));
        resetTutor(now);
        changed(ProfileChanged.Kind.PROFILE);
    }

    public void rate(BillingUnit unit, VndAmount amount, Instant now) {
        requireEditableTutor();
        var old =
                rates.stream().filter(r -> r.billingUnit() == unit).findFirst().orElse(null);
        rates.removeIf(r -> r.billingUnit() == unit);
        rates.add(new Rate(old == null ? ids.get() : old.id(), unit, amount, old == null ? now : old.createdAt(), now));
        changed(ProfileChanged.Kind.RATE);
    }

    public void removeRate(String unit) {
        requireEditableTutor();
        if (!rates.removeIf(r -> r.billingUnit().name().equals(unit))) throw DomainException.missing();
        changed(ProfileChanged.Kind.RATE);
    }

    public void areas(List<UUID> ids, Instant now) {
        requireEditableTutor();
        if (new HashSet<>(ids).size() != ids.size()) throw DomainException.invalid("locationIds", "Duplicate location");
        var prior = List.copyOf(areas);
        areas.clear();
        for (var id : ids) {
            if (id == null) throw DomainException.invalid("locationIds", "Invalid UUID");
            areas.add(prior.stream()
                    .filter(a -> a.locationId().equals(id))
                    .findFirst()
                    .orElse(new Area(id, now)));
        }
        changed(ProfileChanged.Kind.PROFILE);
    }

    public void avatar(ObjectKey key, Instant now) {
        avatar = key == null ? null : key.value();
        updated = now;
        changed(ProfileChanged.Kind.PROFILE);
    }
}
