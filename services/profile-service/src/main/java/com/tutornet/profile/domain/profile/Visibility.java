package com.tutornet.profile.domain.profile;

import java.util.*;

public record Visibility(String visibility, List<String> missingFields) {
    public static Visibility learner(String name, String grade, boolean role) {
        return calculate(name, grade != null && !grade.isBlank(), "currentGrade", role);
    }

    public static Visibility tutor(String name, Integer years, boolean role) {
        return calculate(name, years != null && years >= 0, "experienceYears", role);
    }

    private static Visibility calculate(String name, boolean complete, String field, boolean role) {
        var missing = new ArrayList<String>();
        if (name == null || name.isBlank()) missing.add("fullName");
        if (!complete) missing.add(field);
        return new Visibility(missing.isEmpty() && role ? "PUBLIC" : "HIDDEN", List.copyOf(missing));
    }
}
