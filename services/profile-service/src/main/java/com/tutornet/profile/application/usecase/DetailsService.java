package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.port.in.command.Commands.*;
import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.application.port.out.Locations;
import com.tutornet.profile.application.port.out.ProfileQueries;
import com.tutornet.profile.application.port.out.ProfileRepository;
import com.tutornet.profile.domain.profile.Profile;
import com.tutornet.profile.domain.profile.Profile.*;
import com.tutornet.profile.domain.shared.DomainException;
import com.tutornet.profile.domain.shared.Values.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DetailsService implements com.tutornet.profile.application.port.in.DetailsServicePort {
    private final ProfileRepository profiles;
    private final ProfileQueries queries;
    private final Locations locations;
    private final EventJournal events;

    private final java.time.Clock clock;
    private final java.util.function.Supplier<UUID> ids;

    public DetailsService(
            ProfileRepository profiles,
            ProfileQueries queries,
            Locations locations,
            EventJournal events,
            java.time.Clock clock,
            java.util.function.Supplier<UUID> ids) {
        this.clock = clock;
        this.ids = ids;
        this.profiles = profiles;
        this.queries = queries;
        this.locations = locations;
        this.events = events;
    }

    private void save(Profile p) {
        profiles.save(p);
        p.events().forEach(events::append);
    }

    @Transactional(readOnly = true)
    public Object list(UUID u, boolean e, UUID id) {
        return queries.list(u, e, id);
    }

    @Transactional(readOnly = true)
    public Object list(UUID u, boolean e, UUID id, int page, int size) {
        return queries.list(u, e, id, page, size);
    }

    @Transactional(readOnly = true)
    public Object rates(UUID u) {
        return queries.rates(u);
    }

    @Transactional(readOnly = true)
    public Object areas(UUID u) {
        return queries.areas(u);
    }

    @Transactional(readOnly = true)
    public Object areas(UUID u, int page, int size) {
        return queries.areas(u, page, size);
    }

    @Transactional
    public Object save(UUID user, boolean education, UUID id, DetailPatch c) {
        var p = profiles.lock(user);
        var now = Instant.now(clock);
        boolean create = id == null;
        if (education) {
            var old = create ? null : p.education(id);
            if (create) id = ids.get();
            p.education(
                    new Education(
                            id,
                            c.institutionName().or(old == null ? null : old.institutionName()),
                            c.degree().or(old == null ? null : old.degree()),
                            c.fieldOfStudy().or(old == null ? null : old.fieldOfStudy()),
                            new YearRange(
                                    c.startYear()
                                            .or(old == null ? null : old.years().start()),
                                    c.endYear()
                                            .or(old == null ? null : old.years().end())),
                            c.description().or(old == null ? null : old.description()),
                            create ? now : old.createdAt(),
                            now),
                    now);
        } else {
            p.requireTutor();
            var old = create ? null : p.experience(id);
            if (create) id = ids.get();
            p.experience(
                    new Experience(
                            id,
                            c.title().or(old == null ? null : old.title()),
                            c.organization().or(old == null ? null : old.organization()),
                            new DateRange(
                                    c.startDate()
                                            .or(old == null ? null : old.dates().start()),
                                    c.endDate()
                                            .or(old == null ? null : old.dates().end())),
                            c.description().or(old == null ? null : old.description()),
                            create ? now : old.createdAt(),
                            now),
                    now);
        }
        save(p);
        return queries.list(user, education, id);
    }

    @Transactional
    public void delete(UUID user, boolean education, UUID id) {
        var p = profiles.lock(user);
        if (education) p.removeEducation(id, Instant.now(clock));
        else p.removeExperience(id, Instant.now(clock));
        save(p);
    }

    @Transactional
    public Object rate(UUID user, String unit, BigDecimal amount) {
        BillingUnit b;
        try {
            b = BillingUnit.valueOf(unit);
        } catch (Exception e) {
            throw DomainException.invalid("billingUnit", "Use HOUR, SESSION or MONTH");
        }
        var p = profiles.lock(user);
        p.rate(b, new VndAmount(amount), Instant.now(clock));
        save(p);
        return queries.rate(user, unit);
    }

    @Transactional
    public void deleteRate(UUID user, String unit) {
        var p = profiles.lock(user);
        p.removeRate(unit);
        save(p);
    }

    @Transactional
    public Object areas(UUID user, List<UUID> ids) {
        var p = profiles.lock(user);
        p.requireTutor();
        var seen = new HashSet<UUID>();
        for (var id : ids) {
            if (!seen.add(id)) throw DomainException.invalid("locationIds", "Duplicate location");
            if (!locations.exists(id)) throw DomainException.invalid("locationIds", "Location does not exist");
        }
        p.areas(ids, Instant.now(clock));
        save(p);
        return queries.areas(user);
    }
}
