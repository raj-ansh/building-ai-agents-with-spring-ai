package com.rajkumarpanda.agents.chat;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/** A ChatModel for tests: fixed answer, and it remembers every prompt. */
class StubChatModel implements ChatModel {

    final List<Prompt> prompts = new ArrayList<>();
    private final String answer;

    StubChatModel(String answer) {
        this.answer = answer;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        return new ChatResponse(
                List.of(new Generation(new AssistantMessage(answer))),
                ChatResponseMetadata.builder()
                        .model("stub-model")
                        .usage(new DefaultUsage(120, 30))
                        .build());
    }

    Prompt lastPrompt() {
        return prompts.getLast();
    }
}
