package com.rajkumarpanda.agents.chat.team;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where the warehouse's stock agent lives, and how long to wait for it. */
@ConfigurationProperties("opspilot.team")
public record TeamProperties(String stockAgentUrl, String stockAgentKey,
        Duration stockAgentTimeout) {
}
