package com.rajkumarpanda.agents.tools;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;

/** A tool built at runtime from a value, with no annotated method. */
public final class SupportHoursTool {

    private SupportHoursTool() {
    }

    public static ToolCallback create(String hours) {
        return FunctionToolCallback
                .builder("getSupportHours", () -> hours)
                .description("""
                        Get the opening hours of Kartly's human support
                        team. Use it when the customer asks when they can
                        reach a person.""")
                .inputType(Void.class)
                .toolCallResultConverter(new PlainTextResultConverter())
                .build();
    }
}
