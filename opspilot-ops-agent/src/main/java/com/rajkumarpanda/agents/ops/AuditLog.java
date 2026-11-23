package com.rajkumarpanda.agents.ops;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springaicommunity.agent.tools.ToolCallListener;

/** Every tool call of one task: what the model asked and what it got. */
public final class AuditLog implements ToolCallListener {

    private static final Logger log = LoggerFactory.getLogger(AuditLog.class);

    public record Entry(String tool, String input, String result,
            long millis) {
    }

    private final List<Entry> entries = new CopyOnWriteArrayList<>();

    @Override
    public Object beforeCall(String toolName, String toolInput) {
        return System.nanoTime();
    }

    @Override
    public void afterCall(Object started, String toolName, String toolInput,
            String result) {
        Entry entry = new Entry(toolName, toolInput, result,
                (System.nanoTime() - (long) started) / 1_000_000);
        entries.add(entry);
        log.info("tool {} {} -> {} chars", toolName, shorten(toolInput, 200),
                result == null ? 0 : result.length());
    }

    /** A failed call is logged too, and reported to the model as text. */
    @Override
    public String onError(Object started, String toolName, String toolInput,
            RuntimeException exception) {
        String message = "Error: " + exception.getMessage();
        afterCall(started, toolName, toolInput, message);
        return message;
    }

    public List<Entry> entries() {
        return List.copyOf(entries);
    }

    static String shorten(String text, int max) {
        String flat = text == null ? "" : text.replaceAll("\\s+", " ");
        return flat.length() <= max ? flat : flat.substring(0, max) + "...";
    }
}
