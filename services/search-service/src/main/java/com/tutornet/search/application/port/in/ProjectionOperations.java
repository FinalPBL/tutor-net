package com.tutornet.search.application.port.in;

import com.tutornet.search.domain.ProjectionChange;
import java.util.UUID;

public interface ProjectionOperations {
    void apply(ProjectionChange change);

    void refreshProfile(UUID userId);
}
