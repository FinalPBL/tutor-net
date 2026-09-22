package com.tutornet.profile.application.port.in.command;

public class InvalidEventException extends RuntimeException {
    public InvalidEventException() {
        super("Invalid provisioning event envelope or payload");
    }
}
