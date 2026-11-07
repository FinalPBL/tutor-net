package com.tutornet.profile.platform.id;

import java.util.UUID;

@FunctionalInterface
public interface IdGenerator {
    UUID nextId();
}
