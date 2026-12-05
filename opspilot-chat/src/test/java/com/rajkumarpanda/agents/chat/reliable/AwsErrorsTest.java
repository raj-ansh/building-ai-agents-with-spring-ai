package com.rajkumarpanda.agents.chat.reliable;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.bedrockruntime.model.AccessDeniedException;
import software.amazon.awssdk.services.bedrockruntime.model.ServiceUnavailableException;
import software.amazon.awssdk.services.bedrockruntime.model.ThrottlingException;
import software.amazon.awssdk.services.bedrockruntime.model.ValidationException;

/** Which Bedrock errors mean "try again later" (503). */
class AwsErrorsTest {

    @Test
    void throttlingOutagesAndNetworkErrorsAreWorthAnotherTry() {
        assertThat(UnavailableErrors.worthTryingAgain(ThrottlingException
                .builder().statusCode(429).build())).isTrue();
        assertThat(UnavailableErrors.worthTryingAgain(
                ServiceUnavailableException.builder().statusCode(503)
                        .build())).isTrue();
        assertThat(UnavailableErrors.worthTryingAgain(
                SdkClientException.create("connection refused"))).isTrue();
    }

    @Test
    void noModelAccessOrABadRequestIsNot() {
        assertThat(UnavailableErrors.worthTryingAgain(AccessDeniedException
                .builder().statusCode(403).build())).isFalse();
        assertThat(UnavailableErrors.worthTryingAgain(ValidationException
                .builder().statusCode(400).build())).isFalse();
    }
}
