package com.rajkumarpanda.agents.chat.guard;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

/**
 * One audit line per tool call: who, which tool, with which arguments
 * (redacted), what happened and how long it took. Written to its own
 * logger, so it can go to a store that the application cannot change.
 */
public final class AuditedToolCallback implements ToolCallback {

    static final Logger AUDIT = LoggerFactory.getLogger("opspilot.audit");

    private final ToolCallback delegate;

    public AuditedToolCallback(ToolCallback delegate) {
        this.delegate = delegate;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        return call(toolInput, null);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        long start = System.nanoTime();
        Object customer = toolContext == null ? null
                : toolContext.getContext().get("customerId");
        String tool = delegate.getToolDefinition().name();
        try {
            String result = delegate.call(toolInput, toolContext);
            AUDIT.info("tool={} customer={} outcome=ok ms={} input={}", tool,
                    customer, millis(start), PiiRedactor.redact(toolInput));
            return result;
        } catch (RuntimeException e) {
            AUDIT.warn("tool={} customer={} outcome=error ms={} input={} "
                    + "error={}", tool, customer, millis(start),
                    PiiRedactor.redact(toolInput), e.getMessage());
            throw e;
        }
    }

    private static long millis(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }
}
