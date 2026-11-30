package com.rajkumarpanda.agents.chat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;

import reactor.core.publisher.Flux;

/**
 * A ChatModel that plays a script: each call returns the next scripted
 * assistant message (the last one repeats). Messages can request tools,
 * so tests can drive the whole tool-calling loop without a real model.
 */
class ScriptedChatModel implements ChatModel {

    final List<Prompt> prompts = new ArrayList<>();
    private List<AssistantMessage> steps = List.of();

    void script(AssistantMessage... steps) {
        this.steps = Arrays.asList(steps);
        prompts.clear();
    }

    static AssistantMessage toolCall(String name, String argumentsJson) {
        return AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall(
                        "call_" + name, "function", name, argumentsJson)))
                .build();
    }

    /** One reply that requests several tools at once (name, args, ...). */
    static AssistantMessage parallelToolCalls(String... namesAndArguments) {
        List<AssistantMessage.ToolCall> calls = new ArrayList<>();
        for (int i = 0; i < namesAndArguments.length; i += 2) {
            calls.add(new AssistantMessage.ToolCall("call_" + i, "function",
                    namesAndArguments[i], namesAndArguments[i + 1]));
        }
        return AssistantMessage.builder().content("").toolCalls(calls).build();
    }

    static AssistantMessage text(String text) {
        return new AssistantMessage(text);
    }

    /**
     * Real chat models have options that can carry tools. Without this,
     * ChatClient would have nowhere to put the tools and would drop them.
     */
    @Override
    public ChatOptions getOptions() {
        return ToolCallingChatOptions.builder().build();
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        AssistantMessage step =
                steps.get(Math.min(prompts.size(), steps.size()) - 1);
        return new ChatResponse(List.of(new Generation(step)),
                ChatResponseMetadata.builder()
                        .model("scripted-model")
                        .usage(new DefaultUsage(200, 20))
                        .build());
    }

    /** Each step as one chunk, so tests can drive the streaming loop. */
    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return Flux.defer(() -> Flux.just(call(prompt)));
    }

    /** The tool results Spring AI sent back in the last prompt. */
    List<ToolResponseMessage.ToolResponse> lastToolResponses() {
        return prompts.getLast().getInstructions().stream()
                .filter(ToolResponseMessage.class::isInstance)
                .map(ToolResponseMessage.class::cast)
                .flatMap(m -> m.getResponses().stream())
                .toList();
    }
}
