package com.tutornet.profile.adapter.out.persistence;

import com.tutornet.profile.adapter.out.persistence.entity.TutorCertificatesEntity;
import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.out.CertificateRepository;
import com.tutornet.profile.domain.certificate.Certificate;
import com.tutornet.profile.domain.shared.Values.VerificationStatus;
import jakarta.persistence.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class JpaCertificateRepository implements CertificateRepository {
    @PersistenceContext
    private EntityManager em;

    public Certificate owned(UUID tutor, UUID id) {
        var e = em.find(TutorCertificatesEntity.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (e == null || !e.tutorProfileId.equals(tutor)) throw ApiException.missing();
        return Certificate.restore(new Certificate.State(
                e.id,
                e.tutorProfileId,
                e.certificateName,
                e.issuer,
                e.objectKey,
                VerificationStatus.valueOf(e.verificationStatus),
                e.verifiedByUserId,
                e.verifiedAt,
                e.createdAt,
                e.updatedAt));
    }

    public void create(Certificate c) {
        var e = new TutorCertificatesEntity();
        map(c, e);
        em.persist(e);
        em.flush();
    }

    public void save(Certificate c) {
        var e = em.find(TutorCertificatesEntity.class, c.snapshot().id());
        map(c, e);
        em.flush();
    }

    public void delete(Certificate c) {
        em.remove(em.find(TutorCertificatesEntity.class, c.snapshot().id()));
        em.flush();
    }

    private void map(Certificate c, TutorCertificatesEntity e) {
        var x = c.snapshot();
        e.id = x.id();
        e.tutorProfileId = x.tutorProfileId();
        e.certificateName = x.certificateName();
        e.issuer = x.issuer();
        e.objectKey = x.objectKey();
        e.verificationStatus = x.verificationStatus().name();
        e.verifiedByUserId = x.verifiedByUserId();
        e.verifiedAt = x.verifiedAt();
        e.createdAt = x.createdAt();
        e.updatedAt = x.updatedAt();
    }
}
