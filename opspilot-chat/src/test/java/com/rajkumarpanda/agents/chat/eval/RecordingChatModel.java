package com.rajkumarpanda.agents.chat.eval;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * Keeps the last raw reply of a judge model. Spring AI's evaluators return
 * only pass or fail; this shows what the judge actually wrote.
 */
class RecordingChatModel implements ChatModel {

    private final ChatModel delegate;
    private volatile String lastReply = "";

    RecordingChatModel(ChatModel delegate) {
        this.delegate = delegate;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        ChatResponse response = delegate.call(prompt);
        lastReply = response.getResult().getOutput().getText();
        return response;
    }

    @Override
    public ChatOptions getOptions() {
        return delegate.getOptions();
    }

    /** The last reply, on one line. */
    String lastReply() {
        return lastReply == null ? "" : lastReply.replaceAll("\\s+", " ");
    }
}
