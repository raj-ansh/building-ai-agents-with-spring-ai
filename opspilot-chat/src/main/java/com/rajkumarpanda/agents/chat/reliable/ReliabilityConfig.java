package com.rajkumarpanda.agents.chat.reliable;

import java.net.http.HttpTimeoutException;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.retry.RetryListener;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryState;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.core.retry.Retryable;
import org.springframework.resilience.annotation.EnableResilientMethods;
import org.springframework.web.client.ResourceAccessException;

/** Retries, and @ConcurrencyLimit on the agent services. */
@Configuration(proxyBeanMethods = false)
@EnableResilientMethods
@EnableConfigurationProperties(ReliabilityProperties.class)
class ReliabilityConfig {

    private static final Logger log =
            LoggerFactory.getLogger(ReliabilityConfig.class);

    /** Replaces Spring AI's RetryTemplate, which allows about 22 minutes. */
    @Bean
    RetryTemplate retryTemplate(ReliabilityProperties props) {
        RetryTemplate retry = new RetryTemplate(RetryPolicy.builder()
                .maxRetries(props.modelRetries())
                .delay(Duration.ofSeconds(1))
                .multiplier(2)
                .jitter(Duration.ofMillis(250))
                // All attempts and waits together; no wait starts after it.
                .timeout(props.retryWindow())
                .predicate(ReliabilityConfig::worthRetrying)
                .build());
        retry.setRetryListener(new RetryListener() {
            @Override
            public void beforeRetry(RetryPolicy policy, Retryable<?> call,
                    RetryState state) {
                log.warn("Model call failed, retry {}: {}",
                        state.getRetryCount(),
                        String.valueOf(state.getLastException()));
            }
        });
        return retry;
    }

    /**
     * Retry what fails fast: a refused connection, 429, 5xx. Not a read
     * timeout: the second try would be as slow, and paid for twice.
     */
    static boolean worthRetrying(Throwable error) {
        return error instanceof TransientAiException
                || error instanceof ResourceAccessException
                        && !isTimeout(error);
    }

    private static boolean isTimeout(Throwable error) {
        for (Throwable e = error; e != null; e = e.getCause()) {
            if (e instanceof HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }
}
