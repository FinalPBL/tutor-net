package com.tutornet.marketplace.platform.id;

import java.util.UUID;

@FunctionalInterface
public interface IdGenerator {
    UUID nextId();
}
