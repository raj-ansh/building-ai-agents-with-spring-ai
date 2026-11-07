package com.rajkumarpanda.agents.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** Tools that hand a conversation to people. */
@Component
public class SupportTools {

    public static final String HANDOVER_MESSAGE = "I have passed your "
            + "request to a member of the Kartly support team. They will "
            + "reply by email within one working day.";

    private static final Logger log =
            LoggerFactory.getLogger(SupportTools.class);

    /** returnDirect: the result goes straight to the user, unedited. */
    @Tool(name = "escalateToHuman", returnDirect = true,
            resultConverter = PlainTextResultConverter.class,
            description = """
            Hand the conversation to a human support agent. Use it when the
            customer asks for a person, is very upset, or wants something
            you cannot do, such as a refund or a cancellation.""")
    public String escalateToHuman(
            @ToolParam(description = "One sentence: why a human is needed")
            String reason) {
        log.info("tool escalateToHuman: {}", reason);
        // Chapter 7 stores this as a ticket for the support team.
        return HANDOVER_MESSAGE;
    }
}
