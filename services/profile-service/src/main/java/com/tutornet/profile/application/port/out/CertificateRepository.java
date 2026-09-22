package com.tutornet.profile.application.port.out;

import com.tutornet.profile.domain.certificate.Certificate;
import java.util.UUID;

public interface CertificateRepository {
    Certificate owned(UUID tutor, UUID id);

    void create(Certificate certificate);

    void save(Certificate certificate);

    void delete(Certificate certificate);
}
