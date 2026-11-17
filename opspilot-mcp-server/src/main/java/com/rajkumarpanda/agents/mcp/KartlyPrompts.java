package com.rajkumarpanda.agents.mcp;

import java.util.List;

import org.springframework.ai.mcp.annotation.McpArg;
import org.springframework.ai.mcp.annotation.McpComplete;
import org.springframework.ai.mcp.annotation.McpPrompt;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.core.OrderService;

import io.modelcontextprotocol.spec.McpSchema.CompleteRequest.CompleteArgument;
import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.PromptMessage;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;

/** Ready-made requests a staff member can pick in the client. */
@Component
public class KartlyPrompts {

    private final OrderService orders;

    public KartlyPrompts(OrderService orders) {
        this.orders = orders;
    }

    @McpPrompt(name = "draft-reply", title = "Draft a reply to a customer",
            description = "Draft a short reply about one order")
    public GetPromptResult draftReply(
            @McpArg(name = "orderId", description = "Order ID",
                    required = true) String orderId,
            @McpArg(name = "tone", description = "friendly or formal")
            String tone) {
        String text = """
                Look up order %s with the findOrder tool. Then draft a
                %s reply to the customer about it, in at most four
                sentences. Do not promise refunds; staff decide those.
                """.formatted(orderId, tone == null ? "friendly" : tone);
        // A plain String would become an ASSISTANT message. Say USER.
        return GetPromptResult.builder(List.of(PromptMessage.builder(
                Role.USER, TextContent.builder(text).build()).build()))
                .description("Reply about order " + orderId)
                .build();
    }

    /** Suggestions while the user types an argument of draft-reply. */
    @McpComplete(prompt = "draft-reply")
    public List<String> completeDraftReply(CompleteArgument argument) {
        return switch (argument.name()) {
            case "orderId" -> orders.orderIdsStartingWith(argument.value());
            case "tone" -> List.of("friendly", "formal").stream()
                    .filter(t -> t.startsWith(argument.value())).toList();
            default -> List.of();
        };
    }
}
