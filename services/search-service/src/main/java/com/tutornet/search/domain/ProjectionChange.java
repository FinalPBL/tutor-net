package com.tutornet.search.domain;

import java.util.Objects;
import java.util.UUID;

public record ProjectionChange(UUID id, ProjectionSource source, long revision, ProjectionData snapshot) {
    public ProjectionChange {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(snapshot, "snapshot");
        if (revision <= 0) throw new IllegalArgumentException("Positive source revision required");
        boolean matches =
                switch (source) {
                    case PROFILE -> snapshot instanceof ProjectionData.Profile;
                    case SKILLS -> snapshot instanceof ProjectionData.Skills;
                    case AVAILABILITY -> snapshot instanceof ProjectionData.Availability;
                    case REPUTATION -> snapshot instanceof ProjectionData.Reputation;
                    case OPPORTUNITY -> snapshot instanceof ProjectionData.Opportunity;
                };
        if (!matches) throw new IllegalArgumentException("Snapshot/source mismatch");
    }
}
