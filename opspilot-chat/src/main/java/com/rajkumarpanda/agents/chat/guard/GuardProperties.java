package com.rajkumarpanda.agents.chat.guard;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The prompt-injection defences of the conversation agent, both on in
 * application.yml. The experiment in Chapter 19 switches them off one at
 * a time to measure what each one does.
 */
@ConfigurationProperties("opspilot.guard")
public record GuardProperties(boolean spotlightToolResults,
        boolean replyGuard) {
}
