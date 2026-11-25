package com.rajkumarpanda.agents.chat.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Errors of the chat API as RFC 9457 problem details: a status, a title
 * and a detail that a client can show. No stack traces, no model text.
 */
@RestControllerAdvice(assignableTypes = ChatApiController.class)
class ChatApiErrors {

    /** Thrown when a customer already has a reply in progress. */
    static class Busy extends RuntimeException {
        Busy() {
            super("A reply is already in progress. Wait for it, or stop it.");
        }
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException e) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid request",
                e.getMessage());
    }

    @ExceptionHandler(Busy.class)
    ProblemDetail busy(Busy e) {
        return problem(HttpStatus.TOO_MANY_REQUESTS, "Reply in progress",
                e.getMessage());
    }

    private static ProblemDetail problem(HttpStatus status, String title,
            String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status,
                detail);
        problem.setTitle(title);
        return problem;
    }
}
