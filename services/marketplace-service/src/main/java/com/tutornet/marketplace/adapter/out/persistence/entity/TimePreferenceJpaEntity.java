package com.tutornet.marketplace.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(name = "tutoring_opportunity_time_preferences")
public class TimePreferenceJpaEntity {

    @Id
    public UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false)
    public DayOfWeek dayOfWeek;

    @Column(name = "start_time", nullable = false)
    public LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    public LocalTime endTime;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    protected TimePreferenceJpaEntity() {}

    public TimePreferenceJpaEntity(UUID id, DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime, Instant at) {
        this.id = id;
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
        this.createdAt = at;
    }
}
