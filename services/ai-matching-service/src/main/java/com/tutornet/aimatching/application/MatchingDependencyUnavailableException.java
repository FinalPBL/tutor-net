package com.tutornet.aimatching.application;

public class MatchingDependencyUnavailableException extends RuntimeException {
    public MatchingDependencyUnavailableException(String dependency, Throwable cause) {
        super(dependency + " dependency is unavailable", cause);
    }

    public MatchingDependencyUnavailableException(String dependency) {
        super(dependency + " dependency is not configured");
    }
}
