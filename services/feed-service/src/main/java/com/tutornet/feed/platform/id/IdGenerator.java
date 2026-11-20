package com.tutornet.feed.platform.id;

import java.util.UUID;

@FunctionalInterface
public interface IdGenerator {
    UUID nextId();
}
