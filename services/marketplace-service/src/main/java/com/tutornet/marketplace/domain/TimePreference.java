package com.tutornet.marketplace.domain;

import java.time.DayOfWeek;
import java.time.LocalTime;

/** A learner's preferred weekly time window. Matching criteria only, not a booked schedule. */
public record TimePreference(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime) {
    public TimePreference {
        if (dayOfWeek == null || startTime == null || endTime == null) {
            throw DomainException.invalid("timePreferences", "dayOfWeek, startTime and endTime are required");
        }
        if (!startTime.isBefore(endTime)) {
            throw DomainException.invalid("timePreferences", "startTime must be before endTime");
        }
    }
}
