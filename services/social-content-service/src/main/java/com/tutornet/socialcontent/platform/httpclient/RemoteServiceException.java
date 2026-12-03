package com.tutornet.socialcontent.platform.httpclient;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

public class RemoteServiceException extends RuntimeException {
    private final HttpStatusCode status;
    private final ProblemDetail problem;

    public RemoteServiceException(HttpStatusCode status, ProblemDetail problem) {
        super(problem != null && problem.getDetail() != null ? problem.getDetail() : "Remote service call failed");
        this.status = status;
        this.problem = problem;
    }

    public HttpStatusCode status() {
        return status;
    }

    public ProblemDetail problem() {
        return problem;
    }
}
