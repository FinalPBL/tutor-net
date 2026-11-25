package com.tutornet.socialcontent.platform.context;

public record RequestContext(
        String requestId, String correlationId, String traceId, String spanId, String actorId, String locale) {}
