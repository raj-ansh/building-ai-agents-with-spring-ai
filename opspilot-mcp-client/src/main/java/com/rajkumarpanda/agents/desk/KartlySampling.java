package com.rajkumarpanda.agents.desk;

import java.util.stream.Collectors;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.mcp.annotation.McpSampling;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema.CreateMessageRequest;
import io.modelcontextprotocol.spec.McpSchema.CreateMessageResult;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.SamplingMessage;
import io.modelcontextprotocol.spec.McpSchema.TextContent;

/**
 * Lets the kartly-orders server use this desk's model, but only after
 * the person at the desk has seen the request and the answer.
 */
@Component
class KartlySampling {

    private final ChatClient plainClient;
    private final StaffConsole console;
    private final int maxTokens;

    KartlySampling(ChatModel chatModel, StaffConsole console,
            @Value("${opspilot.desk.sampling-max-tokens:300}") int maxTokens) {
        // No tools, no memory: the server gets a model, nothing more.
        this.plainClient = ChatClient.create(chatModel);
        this.console = console;
        this.maxTokens = maxTokens;
    }

    @McpSampling(clients = "kartly-orders")
    public CreateMessageResult sample(CreateMessageRequest request) {
        String prompt = request.messages().stream()
                .map(KartlySampling::text)
                .collect(Collectors.joining("\n"));
        console.show("[kartly-orders wants to use your model]\n" + prompt);
        if (!yes(console.ask("Allow? [y/N]"))) {
            throw rejected();
        }
        // The server asks for a size; this desk decides the maximum.
        Integer asked = request.maxTokens();
        int limit = asked == null || asked <= 0
                ? maxTokens : Math.min(asked, maxTokens);
        ChatResponse response = plainClient.prompt()
                .system(request.systemPrompt() == null
                        ? "" : request.systemPrompt())
                .user(prompt)
                .options(ChatOptions.builder().maxTokens(limit))
                .call().chatResponse();
        String answer = response.getResult().getOutput().getText();
        console.show("[answer for kartly-orders]\n" + answer);
        if (!yes(console.ask("Send it? [y/N]"))) {
            throw rejected();
        }
        return CreateMessageResult.builder(Role.ASSISTANT, answer,
                        response.getMetadata().getModel())
                .stopReason(CreateMessageResult.StopReason.END_TURN)
                .build();
    }

    private static String text(SamplingMessage message) {
        return message.content() instanceof TextContent t ? t.text()
                : "[" + message.content().type() + " content not shown]";
    }

    private static boolean yes(String answer) {
        return answer != null && answer.trim().equalsIgnoreCase("y");
    }

    /** The error code the MCP spec suggests for a refused request. */
    private static McpError rejected() {
        return McpError.builder(-1)
                .message("User rejected sampling request").build();
    }
}
