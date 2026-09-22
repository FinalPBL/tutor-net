package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;

@Entity
@Table(name = "tutor_certificates")
public class TutorCertificatesEntity {
    @Id
    @Column(name = "id", nullable = false)
    public UUID id;

    @Column(name = "tutor_profile_id", nullable = false)
    public UUID tutorProfileId;

    @Column(name = "certificate_name", nullable = false, length = 255)
    public String certificateName;

    @Column(name = "issuer", nullable = true, length = 255)
    public String issuer;

    @Column(name = "object_key", nullable = false, length = 512)
    public String objectKey;

    @Column(name = "verification_status", nullable = false, length = 32)
    public String verificationStatus;

    @Column(name = "verified_by_user_id", nullable = true)
    public UUID verifiedByUserId;

    @Column(name = "verified_at", nullable = true)
    public Instant verifiedAt;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}
