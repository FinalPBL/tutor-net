package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;

@Entity
@Table(name = "tutor_teaching_areas")
@IdClass(TutorTeachingAreasEntity.Key.class)
public class TutorTeachingAreasEntity {
    @Id
    @Column(name = "tutor_profile_id", nullable = false)
    public UUID tutorProfileId;

    @Id
    @Column(name = "location_id", nullable = false)
    public UUID locationId;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    public static class Key implements java.io.Serializable {
        public UUID tutorProfileId;
        public UUID locationId;

        public Key() {}

        public boolean equals(Object o) {
            return o instanceof Key k
                    && Objects.equals(tutorProfileId, k.tutorProfileId)
                    && Objects.equals(locationId, k.locationId);
        }

        public int hashCode() {
            return Objects.hash(tutorProfileId, locationId);
        }
    }
}
