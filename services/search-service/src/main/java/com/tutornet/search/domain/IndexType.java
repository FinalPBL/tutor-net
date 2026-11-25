package com.tutornet.search.domain;

public enum IndexType {
    TUTORS("tutors"),
    OPPORTUNITIES("opportunities");

    private final String prefix;

    IndexType(String prefix) {
        this.prefix = prefix;
    }

    public String prefix() {
        return prefix;
    }

    public String alias() {
        return prefix + "-read";
    }
}
