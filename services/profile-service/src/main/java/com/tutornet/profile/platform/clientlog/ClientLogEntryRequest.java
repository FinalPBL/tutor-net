package com.tutornet.profile.platform.clientlog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;

public record ClientLogEntryRequest(
        Instant timestamp,

        @NotBlank @Pattern(regexp = "(?i)TRACE|DEBUG|INFO|WARN|ERROR") @Size(max = 16)
        String level,

        @NotBlank @Size(max = 1024) String message,
        @Size(max = 80) String action,
        @Size(max = 20) Map<String, Object> metadata) {}
