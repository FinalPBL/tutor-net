package com.tutornet.profile.application.port.in;

import com.tutornet.profile.application.port.in.command.Commands.CertificatePatch;
import com.tutornet.profile.application.port.out.UploadFile;
import java.time.*;
import java.util.*;

public interface CertificateServicePort {
    Object certificates(UUID user, UUID id);

    Object certificates(UUID user, UUID id, int page, int size);

    Object create(UUID user, CertificatePatch c, UploadFile file);

    Object metadata(UUID user, UUID id, CertificatePatch c);

    Object replace(UUID user, UUID id, UploadFile file);

    void delete(UUID user, UUID id);

    Object url(UUID user, UUID id);
}
