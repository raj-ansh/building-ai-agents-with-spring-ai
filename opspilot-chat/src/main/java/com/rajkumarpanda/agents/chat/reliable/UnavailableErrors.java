package com.rajkumarpanda.agents.chat.reliable;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;

import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.InternalServerException;
import com.anthropic.errors.RateLimitException;

import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.exception.SdkException;

/**
 * When the assistant cannot answer now, say so: 503 with a time to try
 * again, not a 500 with a stack trace after minutes of waiting.
 */
@RestControllerAdvice
class UnavailableErrors {

    private static final Logger log =
            LoggerFactory.getLogger(UnavailableErrors.class);

    @ExceptionHandler(InvocationRejectedException.class)
    ResponseEntity<ProblemDetail> busy(InvocationRejectedException e) {
        return unavailable("The assistant is busy",
                "Too many conversations at once. Please try again.", 5);
    }

    @ExceptionHandler({ TransientAiException.class,
            ResourceAccessException.class, AnthropicIoException.class,
            InternalServerException.class, RateLimitException.class })
    ResponseEntity<ProblemDetail> modelDown(RuntimeException e) {
        log.warn("No model could answer: {}", e.toString());
        return unavailable("The assistant is unavailable",
                "Please try again in a minute.", 60);
    }

    /**
     * Chapter 22: Bedrock's errors are AWS SDK exceptions. Throttling,
     * 5xx and network errors are worth another try later; anything else
     * (no model access, a bad request) is our fault, so it stays a 500.
     */
    @ExceptionHandler(SdkException.class)
    ResponseEntity<ProblemDetail> aws(SdkException e) {
        if (worthTryingAgain(e)) {
            return modelDown(e);
        }
        log.error("Bedrock refused the call", e);
        return ResponseEntity.internalServerError().body(
                ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR));
    }

    static boolean worthTryingAgain(SdkException e) {
        if (e instanceof AwsServiceException s) {
            return s.isThrottlingException() || s.statusCode() >= 500;
        }
        return e instanceof SdkClientException;
    }

    private static ResponseEntity<ProblemDetail> unavailable(String title,
            String detail, int retryAfterSeconds) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE, detail);
        problem.setTitle(title);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER,
                        String.valueOf(retryAfterSeconds))
                .body(problem);
    }
}
