package com.rajkumarpanda.agents.chat;

import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

/**
 * Prompts live in src/main/resources/prompts/{version}/{name}.st,
 * next to the code, in Git, reviewed like code.
 */
@Component
public class PromptLibrary {

    public static final String CUSTOMER_SYSTEM = "customer-system";
    public static final String CUSTOMER_QUESTION = "customer-question";
    public static final String CLASSIFY_INTENT = "classify-intent";
    public static final String TRIAGE_TICKET = "triage-ticket";
    public static final String AGENT_SYSTEM = "agent-system";
    public static final String POLICY_SYSTEM = "policy-system";
    public static final String POLICY_RAG = "policy-rag";

    private final ResourceLoader resources;
    private final String version;

    public PromptLibrary(ResourceLoader resources, PromptProperties props) {
        this.resources = resources;
        this.version = props.version();
        // Fail at startup, not at the first customer request.
        List.of(CUSTOMER_SYSTEM, CUSTOMER_QUESTION, CLASSIFY_INTENT,
                TRIAGE_TICKET, AGENT_SYSTEM, POLICY_SYSTEM, POLICY_RAG)
                .forEach(this::get);
    }

    public Resource get(String name) {
        Resource prompt = resources.getResource(
                "classpath:prompts/%s/%s.st".formatted(version, name));
        if (!prompt.exists()) {
            throw new IllegalStateException(
                    "Prompt '%s' not found for version '%s'"
                            .formatted(name, version));
        }
        return prompt;
    }

    public String version() {
        return version;
    }
}
