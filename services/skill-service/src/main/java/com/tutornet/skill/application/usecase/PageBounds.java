package com.tutornet.skill.application.usecase;

public final class PageBounds {
    private PageBounds() {}

    public static void validate(int page, int size) {
        if (page < 0 || page > 1_000_000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("page must be in 0..1000000 and size in 1..100");
        }
    }
}
