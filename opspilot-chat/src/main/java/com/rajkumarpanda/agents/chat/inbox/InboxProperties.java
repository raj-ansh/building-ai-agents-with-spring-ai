package com.rajkumarpanda.agents.chat.inbox;

import java.time.Duration;

import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the inbox workflow. Each step can use its own model; an
 * empty name means the provider's default model.
 */
@ConfigurationProperties("opspilot.inbox")
public record InboxProperties(String routerModel, String draftModel,
        String checkModel, int promiseVotes, Duration checkTimeout,
        int reviseRounds, int tokenBudget) {

    /** Options for one step: its model (if set) and its token limit. */
    static ChatOptions.Builder<?> options(String model, int maxTokens) {
        ChatOptions.Builder<?> options =
                ChatOptions.builder().maxTokens(maxTokens);
        return model == null || model.isBlank()
                ? options : options.model(model);
    }
}
