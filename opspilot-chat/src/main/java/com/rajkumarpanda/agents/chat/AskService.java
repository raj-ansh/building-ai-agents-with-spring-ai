package com.rajkumarpanda.agents.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.core.OrderService;
import com.rajkumarpanda.agents.core.OrderSummary;

/**
 * Answers one question. If the customer names an order, our code looks it
 * up and puts the facts in the prompt. The model does not choose to look
 * anything up yet: that is a fixed workflow, not an agent (Chapter 6).
 */
@Service
public class AskService {

    static final int BRIEF_MAX_TOKENS = 150;

    private final ChatClient chatClient;
    private final OrderService orderService;

    public AskService(ChatClient chatClient, OrderService orderService) {
        this.chatClient = chatClient;
        this.orderService = orderService;
    }

    public AskResponse ask(AskRequest request) {
        ChatClient.ChatClientRequestSpec prompt = chatClient.prompt()
                .user(userMessage(request));
        if (request.isBrief()) {
            prompt = prompt.options(
                    ChatOptions.builder().maxTokens(BRIEF_MAX_TOKENS));
        }
        ChatResponse response = prompt.call().chatResponse();

        Usage usage = response.getMetadata().getUsage();
        return new AskResponse(
                response.getResult().getOutput().getText(),
                response.getMetadata().getModel(),
                usage.getPromptTokens(),
                usage.getCompletionTokens());
    }

    private String userMessage(AskRequest request) {
        if (request.orderId() == null || request.orderId().isBlank()) {
            return request.question();
        }
        String facts = orderService.findOrder(request.orderId())
                .map(AskService::describe)
                .orElse("No order found with ID " + request.orderId());
        return """
                Order facts from Kartly's database:
                %s

                Customer question: %s
                """.formatted(facts, request.question());
    }

    static String describe(OrderSummary order) {
        return "Order %s for %s: %d x %s, total %s, status %s, carrier %s, "
                .formatted(order.orderId(), order.customerName(),
                        order.quantity(), order.item(), order.total(),
                        order.status(), order.carrier())
                + "placed %s, delivered %s".formatted(order.placedOn(),
                        order.deliveredOn() == null ? "not yet"
                                : order.deliveredOn());
    }
}
