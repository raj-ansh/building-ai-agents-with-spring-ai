package com.rajkumarpanda.agents.chat;

import java.util.function.Consumer;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

/** Tells a listener the tool's name, then runs the tool unchanged. */
final class NotifyingToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final Consumer<String> onCall;

    NotifyingToolCallback(ToolCallback delegate, Consumer<String> onCall) {
        this.delegate = delegate;
        this.onCall = onCall;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        onCall.accept(delegate.getToolDefinition().name());
        return delegate.call(toolInput, toolContext);
    }
}
