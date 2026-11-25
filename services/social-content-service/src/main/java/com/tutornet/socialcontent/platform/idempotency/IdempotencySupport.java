package com.tutornet.socialcontent.platform.idempotency;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@ConditionalOnProperty(prefix = "platform.idempotency", name = "enabled", havingValue = "true")
@Component
public class IdempotencySupport {
    public static final String HEADER = "Idempotency-Key";

    public Optional<IdempotencyKey> from(HttpServletRequest request) {
        String value = request.getHeader(HEADER);
        return value == null || value.isBlank() ? Optional.empty() : Optional.of(new IdempotencyKey(value.trim()));
    }
}
