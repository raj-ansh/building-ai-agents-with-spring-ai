package com.rajkumarpanda.agents.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.stereotype.Service;

/** Turns a free-text customer message into a typed TicketTriage record. */
@Service
public class TriageService {

    private final ChatClient chatClient;

    public TriageService(ChatClient chatClient, PromptLibrary prompts) {
        this.chatClient = chatClient.mutate()
                .defaultSystem(prompts.get(PromptLibrary.TRIAGE_TICKET))
                .defaultOptions(ChatOptions.builder().maxTokens(400))
                .build();
    }

    public TicketTriage triage(String message) {
        return chatClient.prompt()
                .user(message)
                .call()
                .entity(TicketTriage.class, spec -> spec
                        .useProviderStructuredOutput() // if supported
                        .validateSchema());            // check, then retry
    }
}
