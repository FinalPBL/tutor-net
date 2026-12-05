package com.tutornet.marketplace.application.usecase;

public class MatchingDependencyUnavailableException extends RuntimeException {
    public MatchingDependencyUnavailableException(String dependency) {
        super("Matching dependency unavailable: " + dependency);
    }

    public MatchingDependencyUnavailableException(String dependency, Throwable cause) {
        super("Matching dependency unavailable: " + dependency, cause);
    }
}
