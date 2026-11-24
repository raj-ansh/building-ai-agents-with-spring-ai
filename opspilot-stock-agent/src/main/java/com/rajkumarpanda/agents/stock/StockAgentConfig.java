package com.rajkumarpanda.agents.stock;

import java.util.List;

import org.a2aproject.sdk.server.agentexecution.AgentExecutor;
import org.a2aproject.sdk.spec.AgentCapabilities;
import org.a2aproject.sdk.spec.AgentCard;
import org.a2aproject.sdk.spec.AgentInterface;
import org.a2aproject.sdk.spec.AgentSkill;
import org.a2aproject.sdk.spec.TransportProtocol;
import org.springaicommunity.a2a.server.executor.DefaultAgentExecutor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Publishes the stock agent over A2A: an Agent Card that says what it
 * can do, and an executor that answers each message with a ChatClient.
 */
@Configuration
class StockAgentConfig {

    static final String SYSTEM = """
            You are the stock assistant of Kartly's warehouse team. Answer
            questions about stock levels and deliveries with the
            checkStock tool. Answer in one or two sentences. If a product
            is not in the tool's list, say that you do not stock it.""";

    @Bean
    AgentCard agentCard(StockAgentProperties props) {
        return AgentCard.builder()
                .name("Kartly stock agent")
                .description("Stock levels and next deliveries of "
                        + "Kartly products")
                .version("1.0.0")
                .supportedInterfaces(List.of(new AgentInterface(
                        TransportProtocol.JSONRPC.asString(), props.url())))
                .capabilities(AgentCapabilities.builder()
                        .streaming(false).build())
                .defaultInputModes(List.of("text"))
                .defaultOutputModes(List.of("text"))
                .skills(List.of(AgentSkill.builder()
                        .id("stock-level")
                        .name("Stock level")
                        .description("Units in stock and the next "
                                + "delivery date for one product")
                        .tags(List.of("stock", "delivery"))
                        .examples(List.of("Is the table lamp in stock?"))
                        .build()))
                .build();
    }

    @Bean
    AgentExecutor agentExecutor(ChatClient.Builder builder,
            StockTools tools) {
        ChatClient chatClient = builder.defaultSystem(SYSTEM)
                .defaultTools(tools)
                .build();
        return new DefaultAgentExecutor(chatClient, (chat, request) ->
                chat.prompt()
                        .user(DefaultAgentExecutor.extractTextFromMessage(
                                request.getMessage()))
                        .call()
                        .content());
    }
}
