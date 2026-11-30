package com.rajkumarpanda.agents.chat.inbox;

import java.util.function.Function;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.chat.IntentClassifier;
import com.rajkumarpanda.agents.chat.IntentClassifier.Intent;
import com.rajkumarpanda.agents.chat.PromptLibrary;
import com.rajkumarpanda.agents.chat.observe.CallTags;

/**
 * Step 1: one label for one message, with Chapter 4's few-shot prompt.
 * Routing is a small task, so it may use a smaller, cheaper model.
 */
@Component
class InboxRouter {

    private final ChatClient chatClient;

    InboxRouter(ChatClient chatClient, PromptLibrary prompts,
            InboxProperties props) {
        this.chatClient = chatClient.mutate()
                .defaultAdvisors(a -> a.param(CallTags.FEATURE,
                        "inbox-route"))
                .defaultSystem(prompts.get(PromptLibrary.CLASSIFY_INTENT))
                .defaultOptions(
                        InboxProperties.options(props.routerModel(), 10))
                .build();
    }

    Intent route(String message, StepLog log) {
        String label = log.model("route", () -> chatClient.prompt()
                        .messages(IntentClassifier.EXAMPLES)
                        .user(message)
                        .call()
                        .chatResponse(),
                Function.identity()).getResult().getOutput().getText();
        // Anything unexpected becomes OTHER, which goes to staff.
        return IntentClassifier.parse(label);
    }
}
