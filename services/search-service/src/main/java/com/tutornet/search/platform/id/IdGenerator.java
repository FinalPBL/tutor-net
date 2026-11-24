package com.tutornet.search.platform.id;

import java.util.UUID;

@FunctionalInterface
public interface IdGenerator {
    UUID nextId();
}
