package com.tutornet.socialcontent.application.usecase;

public class SocialContentException extends RuntimeException {
    private final int status;
    private final String code;

    public SocialContentException(int status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public static SocialContentException notFound() {
        return new SocialContentException(404, "NOT_FOUND", "Resource not found.");
    }

    public static SocialContentException forbidden() {
        return new SocialContentException(403, "FORBIDDEN", "This operation is not allowed.");
    }

    public static SocialContentException conflict(String message) {
        return new SocialContentException(409, "CONFLICT", message);
    }

    public static SocialContentException badRequest(String message) {
        return new SocialContentException(400, "INVALID_CONTENT", message);
    }
}
