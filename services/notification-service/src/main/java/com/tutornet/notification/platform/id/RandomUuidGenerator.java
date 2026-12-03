package com.tutornet.notification.platform.id;

import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public final class RandomUuidGenerator implements IdGenerator {
    @Override
    public UUID nextId() {
        return UUID.randomUUID();
    }
}
