package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.in.command.Commands.*;
import com.tutornet.profile.application.port.in.command.PatchField;
import com.tutornet.profile.application.port.out.IdentityClient.AccessContext;
import com.tutornet.profile.domain.shared.Values.*;
import java.util.*;
import java.util.function.Function;
import tools.jackson.databind.JsonNode;

public final class CommandParser {
    private CommandParser() {}

    private static <T> PatchField<T> field(JsonNode j, String n, Function<String, T> read) {
        return j.has(n) ? PatchField.of(read.apply(n)) : PatchField.absent();
    }

    private static PatchField<String> text(JsonNode j, String n, int max) {
        return field(j, n, x -> MergePatch.text(j, x, max));
    }

    public static ProfilePatch profile(JsonNode j, AccessContext access) {
        MergePatch.allowed(j, "fullName", "bio", "locationId", "learner", "tutor");
        for (String section : List.of("learner", "tutor"))
            if (j.has(section)) {
                boolean permitted = section.equals("tutor")
                        ? access.permits("TUTOR") || access.permits("LEARNER")
                        : access.permits("LEARNER");
                if (!permitted) throw new ApiException(403, "FORBIDDEN", "Role required", section);
                if (!j.get(section).isObject()) throw ApiException.invalid(section, "Must be an object");
            }
        PatchField<LearnerPatch> l = PatchField.absent();
        PatchField<TutorPatch> t = PatchField.absent();
        if (j.has("learner")) {
            var n = j.get("learner");
            try {
                MergePatch.allowed(n, "currentGrade");
                l = PatchField.of(new LearnerPatch(text(n, "currentGrade", 50)));
            } catch (ApiException e) {
                throw prefix(e, "learner");
            }
        }
        if (j.has("tutor")) {
            var n = j.get("tutor");
            try {
                MergePatch.allowed(n, "experienceYears", "teachingMode");
                t = PatchField.of(new TutorPatch(
                        field(n, "experienceYears", x -> MergePatch.years(n)),
                        field(
                                n,
                                "teachingMode",
                                x -> TeachingMode.valueOf(Fields.choice(n, x, "ONLINE", "OFFLINE", "BOTH")))));
            } catch (ApiException e) {
                throw prefix(e, "tutor");
            }
        }
        return new ProfilePatch(
                field(j, "fullName", x -> Fields.required(j, x, 150)),
                text(j, "bio", Integer.MAX_VALUE),
                field(j, "locationId", x -> MergePatch.uuid(j, x)),
                l,
                t);
    }

    private static ApiException prefix(ApiException e, String s) {
        return new ApiException(e.status, e.code, e.getMessage(), s + (e.field == null ? "" : "." + e.field));
    }

    public static DetailPatch detail(JsonNode j, boolean education) {
        MergePatch.allowed(
                j,
                education
                        ? new String[] {
                            "institutionName", "degree", "fieldOfStudy", "startYear", "endYear", "description"
                        }
                        : new String[] {"title", "organization", "startDate", "endDate", "description"});
        return new DetailPatch(
                text(j, "institutionName", 255),
                text(j, "degree", 150),
                text(j, "fieldOfStudy", 255),
                field(j, "startYear", x -> Fields.year(j, x)),
                field(j, "endYear", x -> Fields.year(j, x)),
                text(j, "title", 255),
                text(j, "organization", 255),
                field(j, "startDate", x -> {
                    var d = Fields.date(j, x);
                    return d;
                }),
                field(j, "endDate", x -> {
                    var d = Fields.date(j, x);
                    return d;
                }),
                text(j, "description", Integer.MAX_VALUE));
    }

    public static CertificatePatch certificate(JsonNode j) {
        MergePatch.allowed(j, "certificateName", "issuer");
        return new CertificatePatch(text(j, "certificateName", 255), text(j, "issuer", 255));
    }

    public static java.math.BigDecimal amount(JsonNode j) {
        MergePatch.allowed(j, "amount");
        return Fields.amount(j);
    }

    public static VerificationStatus decision(JsonNode j) {
        MergePatch.allowed(j, "status");
        return VerificationStatus.valueOf(Fields.choice(j, "status", "VERIFIED", "REJECTED"));
    }

    public static List<UUID> areas(JsonNode j) {
        MergePatch.allowed(j, "locationIds");
        var a = j.get("locationIds");
        if (a == null || !a.isArray()) throw ApiException.invalid("locationIds", "Array of UUIDs required");
        List<UUID> result = new ArrayList<>();
        for (var n : a) {
            try {
                var id = UUID.fromString(n.asString());
                if (!id.toString().equalsIgnoreCase(n.asString())) throw new IllegalArgumentException();
                result.add(id);
            } catch (Exception e) {
                throw ApiException.invalid("locationIds", "Invalid UUID");
            }
        }
        return List.copyOf(result);
    }
}
