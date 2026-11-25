package com.rajkumarpanda.agents.chat.api;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Limits of the chat API: message size and how long a reply may take. */
@ConfigurationProperties("opspilot.chat")
public record ChatApiProperties(int maxMessageLength,
        Duration streamTimeout) {
}
