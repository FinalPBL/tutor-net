package com.tutornet.marketplace.adapter.out.persistence.entity;

import com.tutornet.marketplace.domain.OpportunityDetails.FeeUnit;
import com.tutornet.marketplace.domain.OpportunityDetails.TeachingMode;
import com.tutornet.marketplace.domain.TutoringOpportunity.Status;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "tutoring_opportunities")
public class OpportunityJpaEntity {

    @Id
    public UUID id;

    @Column(name = "learner_user_id", nullable = false)
    public UUID learnerUserId;

    @Column(name = "subject_id", nullable = false)
    public UUID subjectId;

    @Column(name = "grade_id", nullable = false)
    public UUID gradeId;

    @Column(nullable = false)
    public String title;

    @Column(nullable = false, columnDefinition = "text")
    public String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "teaching_mode", nullable = false)
    public TeachingMode teachingMode;

    public String province;

    public String district;

    @Column(name = "online_platform")
    public String onlinePlatform;

    @Column(name = "sessions_per_week")
    public Integer sessionsPerWeek;

    @Column(name = "tutor_requirements", columnDefinition = "text")
    public String tutorRequirements;

    @Column(name = "fee_amount", precision = 12, scale = 2)
    public BigDecimal feeAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "fee_unit")
    public FeeUnit feeUnit;

    @Column(name = "fee_negotiable", nullable = false)
    public boolean feeNegotiable;

    @Column(name = "expected_start_date")
    public LocalDate expectedStartDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    public Status status;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "opportunity_id", nullable = false, updatable = false)
    public List<TimePreferenceJpaEntity> timePreferences = new ArrayList<>();

    protected OpportunityJpaEntity() {}

    public OpportunityJpaEntity(UUID id) {
        this.id = id;
    }
}
