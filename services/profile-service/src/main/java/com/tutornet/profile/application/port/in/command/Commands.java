package com.tutornet.profile.application.port.in.command;

import com.tutornet.profile.domain.shared.Values.TeachingMode;
import java.time.LocalDate;
import java.util.UUID;

public final class Commands {
    private Commands() {}

    public record LearnerPatch(PatchField<String> currentGrade) {
        public boolean empty() {
            return !currentGrade.present();
        }
    }

    public record TutorPatch(PatchField<Integer> experienceYears, PatchField<TeachingMode> teachingMode) {
        public boolean empty() {
            return !experienceYears.present() && !teachingMode.present();
        }
    }

    public record ProfilePatch(
            PatchField<String> fullName,
            PatchField<String> bio,
            PatchField<UUID> locationId,
            PatchField<LearnerPatch> learner,
            PatchField<TutorPatch> tutor) {}

    public record DetailPatch(
            PatchField<String> institutionName,
            PatchField<String> degree,
            PatchField<String> fieldOfStudy,
            PatchField<Integer> startYear,
            PatchField<Integer> endYear,
            PatchField<String> title,
            PatchField<String> organization,
            PatchField<LocalDate> startDate,
            PatchField<LocalDate> endDate,
            PatchField<String> description) {}

    public record CertificatePatch(PatchField<String> certificateName, PatchField<String> issuer) {
        public boolean empty() {
            return !certificateName.present() && !issuer.present();
        }
    }
}
