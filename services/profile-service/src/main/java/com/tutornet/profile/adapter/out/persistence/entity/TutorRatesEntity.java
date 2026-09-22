package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Entity
@Table(name = "tutor_rates")
public class TutorRatesEntity {
    @Id
    @Column(name = "id", nullable = false)
    public UUID id;

    @Column(name = "tutor_profile_id", nullable = false)
    public UUID tutorProfileId;

    @Column(name = "billing_unit", nullable = false, length = 32)
    public String billingUnit;

    @Column(name = "amount", nullable = false, precision = 12, scale = 2)
    public BigDecimal amount;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}
