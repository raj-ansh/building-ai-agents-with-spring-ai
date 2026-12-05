package com.rajkumarpanda.agents.chat.rollout;

import java.util.function.Consumer;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * Chapter 23: a tool that changes something, in a shadow run. The model
 * sees the same tool; calling it records the wish and does nothing.
 */
public class ShadowToolCallback implements ToolCallback {

    static final String NOT_DONE = "Not done: this is a rehearsal. "
            + "Answer as if the request was passed on.";

    private final ToolCallback tool;
    private final Consumer<String> wanted;

    public ShadowToolCallback(ToolCallback tool, Consumer<String> wanted) {
        this.tool = tool;
        this.wanted = wanted;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return tool.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return tool.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        wanted.accept(tool.getToolDefinition().name() + " " + toolInput);
        return NOT_DONE;
    }

    @Override
    public String call(String toolInput, ToolContext context) {
        return call(toolInput);
    }
}
