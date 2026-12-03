package com.tutornet.socialcontent.platform.id;

import java.util.UUID;

public final class FixedIdGenerator implements IdGenerator {
    private final UUID value;

    public FixedIdGenerator(UUID value) {
        this.value = value;
    }

    @Override
    public UUID nextId() {
        return value;
    }
}
