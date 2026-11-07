package com.rajkumarpanda.agents.chat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import reactor.core.publisher.Flux;

/**
 * A ChatModel for tests. It replies with the given answers in order
 * (repeating the last one), streams answers word by word, and remembers
 * every prompt.
 */
class StubChatModel implements ChatModel {

    final List<Prompt> prompts = new ArrayList<>();
    private final List<String> answers;

    StubChatModel(String... answers) {
        this.answers = Arrays.asList(answers);
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        return response(nextAnswer());
    }

    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        prompts.add(prompt);
        String[] words = nextAnswer().split("(?<= )");
        return Flux.fromArray(words).map(StubChatModel::response);
    }

    private String nextAnswer() {
        int index = Math.min(prompts.size(), answers.size()) - 1;
        return answers.get(index);
    }

    private static ChatResponse response(String text) {
        return new ChatResponse(
                List.of(new Generation(new AssistantMessage(text))),
                ChatResponseMetadata.builder()
                        .model("stub-model")
                        .usage(new DefaultUsage(120, 30))
                        .build());
    }

    Prompt lastPrompt() {
        return prompts.getLast();
    }
}
