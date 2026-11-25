package com.tutornet.search.application;

public class SearchFailure extends RuntimeException {
    private final String code;
    private final int status;

    public SearchFailure(int status, String code, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
    }

    public String code() {
        return code;
    }

    public int status() {
        return status;
    }

    public static SearchFailure unavailable(String code) {
        return new SearchFailure(503, code, "Search dependency is unavailable or incomplete");
    }
}
