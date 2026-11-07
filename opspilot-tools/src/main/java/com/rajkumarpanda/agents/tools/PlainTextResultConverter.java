package com.rajkumarpanda.agents.tools;

import java.lang.reflect.Type;

import org.springframework.ai.tool.execution.ToolCallResultConverter;

/**
 * Spring AI turns tool results into JSON by default, so a String becomes
 * "a quoted string". That is fine for the model, but a returnDirect tool's
 * result goes straight to the user. This converter keeps text as text.
 */
public class PlainTextResultConverter implements ToolCallResultConverter {

    @Override
    public String convert(Object result, Type returnType) {
        return result == null ? "" : result.toString();
    }
}
