package com.tutornet.profile.adapter.out.persistence;

import static com.tutornet.profile.adapter.out.persistence.JpaValues.*;

import com.tutornet.profile.adapter.out.persistence.entity.*;
import com.tutornet.profile.domain.profile.Profile;
import com.tutornet.profile.domain.profile.Profile.*;
import com.tutornet.profile.domain.shared.Values.*;
import com.tutornet.profile.platform.id.IdGenerator;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class JpaProfileRepository implements com.tutornet.profile.application.port.out.ProfileRepository {
    @PersistenceContext
    private EntityManager em;

    private final ProfileReadStore db;
    private final IdGenerator ids;

    public JpaProfileRepository(ProfileReadStore db, IdGenerator ids) {
        this.ids = ids;
        this.db = db;
    }

    static UUID id(Map<String, Object> m) {
        return (UUID) m.get("id");
    }

    public Profile lock(UUID user) {
        var p = db.profile(user, true);
        UUID pid = id(p);
        var lr = db.rows("SELECT * FROM learner_profiles WHERE user_profile_id=?", pid);
        Learner l = null;
        if (!lr.isEmpty()) {
            var x = lr.getFirst();
            l = new Learner(id(x), (String) x.get("currentGrade"), time(x.get("createdAt")), time(x.get("updatedAt")));
        }
        var tr = db.rows("SELECT * FROM tutor_profiles WHERE user_profile_id=?", pid);
        Tutor t = null;
        if (!tr.isEmpty()) {
            var x = tr.getFirst();
            t = new Tutor(
                    id(x),
                    (Integer) x.get("experienceYears"),
                    TeachingMode.valueOf((String) x.get("teachingMode")),
                    VerificationStatus.valueOf((String) x.get("verificationStatus")),
                    Boolean.TRUE.equals(x.get("explicitApplication")),
                    time(x.get("createdAt")),
                    time(x.get("updatedAt")));
        }
        var edu = db.rows("SELECT * FROM educations WHERE user_profile_id=? ORDER BY created_at,id", pid).stream()
                .map(x -> new Education(
                        id(x),
                        (String) x.get("institutionName"),
                        (String) x.get("degree"),
                        (String) x.get("fieldOfStudy"),
                        new YearRange((Integer) x.get("startYear"), (Integer) x.get("endYear")),
                        (String) x.get("description"),
                        time(x.get("createdAt")),
                        time(x.get("updatedAt"))))
                .toList();
        List<Experience> ex = List.of();
        List<Rate> rates = List.of();
        List<Area> areas = List.of();
        if (t != null) {
            ex =
                    db
                            .rows(
                                    "SELECT * FROM tutor_experiences WHERE tutor_profile_id=? ORDER BY created_at,id",
                                    t.id())
                            .stream()
                            .map(x -> new Experience(
                                    id(x),
                                    (String) x.get("title"),
                                    (String) x.get("organization"),
                                    new DateRange(date(x.get("startDate")), date(x.get("endDate"))),
                                    (String) x.get("description"),
                                    time(x.get("createdAt")),
                                    time(x.get("updatedAt"))))
                            .toList();
            rates = db.rows("SELECT * FROM tutor_rates WHERE tutor_profile_id=?", t.id()).stream()
                    .map(x -> new Rate(
                            id(x),
                            BillingUnit.valueOf((String) x.get("billingUnit")),
                            new VndAmount((java.math.BigDecimal) x.get("amount")),
                            time(x.get("createdAt")),
                            time(x.get("updatedAt"))))
                    .toList();
            areas = db.rows("SELECT * FROM tutor_teaching_areas WHERE tutor_profile_id=?", t.id()).stream()
                    .map(x -> new Area((UUID) x.get("locationId"), time(x.get("createdAt"))))
                    .toList();
        }
        return Profile.restore(
                new State(
                        pid,
                        user,
                        (String) p.get("fullName"),
                        (String) p.get("bio"),
                        (UUID) p.get("locationId"),
                        (String) p.get("avatarObjectKey"),
                        time(p.get("createdAt")),
                        time(p.get("updatedAt")),
                        l,
                        t,
                        edu,
                        ex,
                        rates,
                        areas),
                ids::nextId);
    }

    public boolean provision(Profile profile) {
        var s = profile.snapshot();
        // Serialize provision by user before checking existence. Native SQL is used only for PostgreSQL lock semantics.
        em.createNativeQuery("SELECT pg_advisory_xact_lock(hashtextextended(cast(?1 as text),0))")
                .setParameter(1, s.userId().toString())
                .getSingleResult();
        if (!em.createQuery("select p.id from UserProfile p where p.userId=:user", UUID.class)
                .setParameter("user", s.userId())
                .getResultList()
                .isEmpty()) return false;
        var e = new UserProfile();
        e.id = s.id();
        e.userId = s.userId();
        e.fullName = s.fullName();
        e.createdAt = s.createdAt();
        e.updatedAt = s.updatedAt();
        em.persist(e);
        em.flush();
        return true;
    }

    public void save(Profile p) {
        var a = p.original();
        var b = p.snapshot();
        var u = em.find(UserProfile.class, b.id());
        u.fullName = b.fullName();
        u.bio = b.bio();
        u.locationId = b.locationId();
        u.avatarObjectKey = b.avatarObjectKey();
        u.updatedAt = b.updatedAt();
        if (b.learner() != null) {
            var x = b.learner();
            var e = em.find(LearnerProfile.class, x.id());
            boolean fresh = e == null;
            if (fresh) e = new LearnerProfile();
            e.id = x.id();
            e.userProfileId = b.id();
            e.currentGrade = x.currentGrade();
            e.createdAt = x.createdAt();
            e.updatedAt = x.updatedAt();
            if (fresh) em.persist(e);
        }
        if (b.tutor() != null) {
            var x = b.tutor();
            var e = em.find(TutorProfile.class, x.id());
            boolean fresh = e == null;
            if (fresh) e = new TutorProfile();
            e.id = x.id();
            e.userProfileId = b.id();
            e.experienceYears = x.experienceYears();
            e.teachingMode = x.teachingMode().name();
            e.verificationStatus = x.verificationStatus().name();
            e.explicitApplication = x.application();
            e.createdAt = x.createdAt();
            e.updatedAt = x.updatedAt();
            if (fresh) em.persist(e);
        }
        for (var x : a.educations())
            if (b.educations().stream().noneMatch(y -> y.id().equals(x.id())))
                em.remove(em.find(EducationsEntity.class, x.id()));
        for (var x : b.educations()) {
            var e = em.find(EducationsEntity.class, x.id());
            boolean fresh = e == null;
            if (fresh) e = new EducationsEntity();
            e.id = x.id();
            e.userProfileId = b.id();
            e.createdAt = x.createdAt();
            e.updatedAt = x.updatedAt();
            e.institutionName = x.institutionName();
            e.degree = x.degree();
            e.fieldOfStudy = x.fieldOfStudy();
            e.startYear = x.years().start();
            e.endYear = x.years().end();
            e.description = x.description();
            if (fresh) em.persist(e);
        }
        for (var x : a.experiences())
            if (b.experiences().stream().noneMatch(y -> y.id().equals(x.id())))
                em.remove(em.find(TutorExperiencesEntity.class, x.id()));
        for (var x : b.experiences()) {
            var e = em.find(TutorExperiencesEntity.class, x.id());
            boolean fresh = e == null;
            if (fresh) e = new TutorExperiencesEntity();
            e.id = x.id();
            e.tutorProfileId = b.tutor().id();
            e.createdAt = x.createdAt();
            e.updatedAt = x.updatedAt();
            e.title = x.title();
            e.organization = x.organization();
            e.startDate = x.dates().start();
            e.endDate = x.dates().end();
            e.description = x.description();
            if (fresh) em.persist(e);
        }
        for (var x : a.rates())
            if (b.rates().stream().noneMatch(y -> y.id().equals(x.id())))
                em.remove(em.find(TutorRatesEntity.class, x.id()));
        for (var x : b.rates()) {
            var e = em.find(TutorRatesEntity.class, x.id());
            boolean fresh = e == null;
            if (fresh) e = new TutorRatesEntity();
            e.id = x.id();
            e.tutorProfileId = b.tutor().id();
            e.createdAt = x.createdAt();
            e.updatedAt = x.updatedAt();
            e.billingUnit = x.billingUnit().name();
            e.amount = x.amount().value();
            if (fresh) em.persist(e);
        }
        if (b.tutor() != null) {
            for (var x : a.areas())
                if (b.areas().stream().noneMatch(y -> y.locationId().equals(x.locationId()))) {
                    var k = new TutorTeachingAreasEntity.Key();
                    k.tutorProfileId = b.tutor().id();
                    k.locationId = x.locationId();
                    em.remove(em.find(TutorTeachingAreasEntity.class, k));
                }
            for (var x : b.areas())
                if (a.areas().stream().noneMatch(y -> y.locationId().equals(x.locationId()))) {
                    var e = new TutorTeachingAreasEntity();
                    e.tutorProfileId = b.tutor().id();
                    e.locationId = x.locationId();
                    e.createdAt = x.createdAt();
                    em.persist(e);
                }
        }
        em.flush();
    }
}
