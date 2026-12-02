package com.rajkumarpanda.agents.chat.reliable;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limits for model calls. modelRetries and retryWindow apply to providers
 * that use Spring AI's RetryTemplate, such as Ollama; Claude's SDK retries
 * on its own (spring.ai.anthropic.max-retries).
 */
@ConfigurationProperties("opspilot.reliability")
public record ReliabilityProperties(int modelRetries, Duration retryWindow,
        int maxConcurrentTurns) {
}
