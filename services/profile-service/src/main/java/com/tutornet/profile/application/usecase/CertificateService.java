package com.tutornet.profile.application.usecase;

import com.tutornet.profile.application.port.in.command.Commands.CertificatePatch;
import com.tutornet.profile.application.port.out.CertificateRepository;
import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.application.port.out.FileLifecycle;
import com.tutornet.profile.application.port.out.ProfileQueries;
import com.tutornet.profile.application.port.out.ProfileRepository;
import com.tutornet.profile.application.port.out.UploadFile;
import com.tutornet.profile.domain.certificate.Certificate;
import com.tutornet.profile.domain.shared.Values.ObjectKey;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CertificateService implements com.tutornet.profile.application.port.in.CertificateServicePort {
    private final ProfileRepository profiles;
    private final CertificateRepository certificates;
    private final ProfileQueries queries;
    private final EventJournal events;
    private final FileLifecycle storage;

    private final java.time.Clock clock;
    private final java.util.function.Supplier<UUID> ids;

    public CertificateService(
            ProfileRepository profiles,
            CertificateRepository certificates,
            ProfileQueries queries,
            EventJournal events,
            FileLifecycle storage,
            java.time.Clock clock,
            java.util.function.Supplier<UUID> ids) {
        this.clock = clock;
        this.ids = ids;
        this.profiles = profiles;
        this.certificates = certificates;
        this.queries = queries;
        this.events = events;
        this.storage = storage;
    }

    @Transactional(readOnly = true)
    public Object certificates(UUID user, UUID id) {
        return queries.certificates(user, id);
    }

    @Transactional(readOnly = true)
    public Object certificates(UUID user, UUID id, int page, int size) {
        return queries.certificates(user, id, page, size);
    }

    @Transactional
    public Object create(UUID user, CertificatePatch c, UploadFile file) {
        var p = profiles.lock(user);
        var tid = p.requireEditableTutor().id();
        var now = Instant.now(clock);
        String name = com.tutornet.profile.domain.shared.Values.text(
                c.certificateName().value(), "certificateName", 255, true);
        String issuer =
                com.tutornet.profile.domain.shared.Values.text(c.issuer().value(), "issuer", 255, false);
        String key = storage.upload(user, file, true, null);
        var cert = Certificate.create(ids.get(), tid, name, issuer, new ObjectKey(key), now);
        certificates.create(cert);
        events.append(cert.changed(user));
        return queries.certificates(user, cert.snapshot().id());
    }

    @Transactional
    public Object metadata(UUID user, UUID id, CertificatePatch c) {
        var p = profiles.lock(user);
        var cert = certificates.owned(p.requireEditableTutor().id(), id);
        if (!c.empty()) {
            var s = cert.snapshot();
            cert.metadata(
                    c.certificateName().or(s.certificateName()), c.issuer().or(s.issuer()), Instant.now(clock));
            certificates.save(cert);
            events.append(cert.changed(user));
        }
        return queries.certificates(user, id);
    }

    @Transactional
    public Object replace(UUID user, UUID id, UploadFile file) {
        var p = profiles.lock(user);
        var cert = certificates.owned(p.requireEditableTutor().id(), id);
        String key = storage.upload(user, file, true, cert.snapshot().objectKey());
        cert.replace(new ObjectKey(key), Instant.now(clock));
        certificates.save(cert);
        events.append(cert.changed(user));
        return queries.certificates(user, id);
    }

    @Transactional
    public void delete(UUID user, UUID id) {
        var p = profiles.lock(user);
        var cert = certificates.owned(p.requireEditableTutor().id(), id);
        certificates.delete(cert);
        storage.deleteAfterCommit(cert.snapshot().objectKey());
        events.append(cert.changed(user));
    }

    @Transactional(readOnly = true)
    public Object url(UUID user, UUID id) {
        return storage.url(queries.fileKey(user, id));
    }
}
