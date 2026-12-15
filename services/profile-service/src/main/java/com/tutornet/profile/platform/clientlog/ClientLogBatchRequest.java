package com.tutornet.profile.platform.clientlog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Transport payload for bounded client-log ingestion.
 *
 * <p>The endpoint's byte ceiling is enforced before JSON parsing by the dedicated inbound filter;
 * this DTO limits the number of parsed events.
 */
public record ClientLogBatchRequest(
        @NotEmpty @Size(max = 100) List<@NotNull @Valid ClientLogEntryRequest> events) {}
