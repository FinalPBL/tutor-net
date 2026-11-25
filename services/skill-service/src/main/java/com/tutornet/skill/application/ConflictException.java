package com.tutornet.skill.application;

/**
 * Thrown when a command collides with existing state, such as a duplicate code. Mapped to HTTP 409.
 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
