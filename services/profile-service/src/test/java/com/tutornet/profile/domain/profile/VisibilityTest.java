package com.tutornet.profile.domain.profile;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

class VisibilityTest {
    @Test
    void zeroExperienceIsPublicWithoutCertificateOrMode() {
        assertThat(Visibility.tutor("An", 0, true).visibility()).isEqualTo("PUBLIC");
    }

    @Test
    void deletedNameHidesBothTypes() {
        assertThat(Visibility.tutor(null, 0, true).visibility()).isEqualTo("HIDDEN");
        assertThat(Visibility.learner(null, "10", true).missingFields()).containsExactly("fullName");
    }

    @Test
    void gradeAndExperienceAreRequired() {
        assertThat(Visibility.learner("An", null, true).missingFields()).containsExactly("currentGrade");
        assertThat(Visibility.tutor("An", null, true).missingFields()).containsExactly("experienceYears");
        assertThat(Visibility.tutor("An", -1, true).visibility()).isEqualTo("HIDDEN");
    }

    @Test
    void roleRemovalHidesCompleteProfile() {
        assertThat(Visibility.tutor("An", 5, false).visibility()).isEqualTo("HIDDEN");
    }
}
