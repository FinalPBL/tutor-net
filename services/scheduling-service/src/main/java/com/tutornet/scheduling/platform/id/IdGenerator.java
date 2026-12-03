package com.tutornet.scheduling.platform.id;

import java.util.UUID;

@FunctionalInterface
public interface IdGenerator {
    UUID nextId();
}
