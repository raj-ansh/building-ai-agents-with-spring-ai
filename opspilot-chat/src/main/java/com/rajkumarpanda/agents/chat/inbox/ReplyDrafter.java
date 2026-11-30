package com.rajkumarpanda.agents.chat.inbox;

import java.util.function.Function;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.chat.PromptLibrary;
import com.rajkumarpanda.agents.chat.observe.CallTags;

/**
 * Drafts a reply from facts that code has gathered. The model gets no
 * tools: everything it may say is in the facts.
 */
@Component
class ReplyDrafter {

    private final ChatClient chatClient;
    private final PromptLibrary prompts;

    ReplyDrafter(ChatClient chatClient, PromptLibrary prompts,
            InboxProperties props) {
        this.chatClient = chatClient.mutate()
                .defaultAdvisors(a -> a.param(CallTags.FEATURE,
                        "inbox-draft"))
                .defaultSystem(prompts.get(PromptLibrary.CUSTOMER_SYSTEM))
                .defaultOptions(
                        InboxProperties.options(props.draftModel(), 300))
                .build();
        this.prompts = prompts;
    }

    String draft(String facts, String message, StepLog log) {
        return log.model("draft", () -> chatClient.prompt()
                        .user(u -> u
                                .text(prompts.get(
                                        PromptLibrary.CUSTOMER_QUESTION))
                                .param("facts", facts)
                                .param("question", message))
                        .call()
                        .chatResponse(),
                Function.identity()).getResult().getOutput().getText();
    }
}
