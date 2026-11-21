package com.rajkumarpanda.agents.chat;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.core.OrderService;
import com.rajkumarpanda.agents.core.OrderSummary;

import reactor.core.publisher.Flux;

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
    private final PromptLibrary prompts;

    public AskService(ChatClient chatClient, OrderService orderService,
            PromptLibrary prompts) {
        this.chatClient = chatClient;
        this.orderService = orderService;
        this.prompts = prompts;
    }

    public AskResponse ask(AskRequest request) {
        ChatResponse response = prompt(request).call().chatResponse();

        Usage usage = response.getMetadata().getUsage();
        return new AskResponse(
                response.getResult().getOutput().getText(),
                response.getMetadata().getModel(),
                usage.getPromptTokens(),
                usage.getCompletionTokens(),
                prompts.version());
    }

    /** The same question, but the answer arrives piece by piece. */
    public Flux<String> stream(AskRequest request) {
        return prompt(request).stream().content();
    }

    private ChatClient.ChatClientRequestSpec prompt(AskRequest request) {
        ChatClient.ChatClientRequestSpec prompt = chatClient.prompt()
                .user(u -> u
                        .text(prompts.get(PromptLibrary.CUSTOMER_QUESTION))
                        .param("facts", facts(request))
                        .param("question", request.question()));
        if (request.isBrief()) {
            prompt = prompt.options(
                    ChatOptions.builder().maxTokens(BRIEF_MAX_TOKENS));
        }
        return prompt;
    }

    private String facts(AskRequest request) {
        if (request.orderId() == null || request.orderId().isBlank()) {
            return "No order ID was given.";
        }
        return orderService.findOrder(request.orderId())
                .map(AskService::describe)
                .orElse("No order found with ID " + request.orderId());
    }

    public static String describe(OrderSummary order) {
        String text = "Order %s for %s: %d x %s, total %s, status %s, "
                .formatted(order.orderId(), order.customerName(),
                        order.quantity(), order.item(), order.total(),
                        order.status())
                + "carrier %s, placed %s, delivered %s".formatted(
                        order.carrier(), order.placedOn(),
                        order.deliveredOn() == null ? "not yet"
                                : order.deliveredOn());
        if (order.deliveryNote() != null) {
            text += ". Delivery note from customer: " + order.deliveryNote();
        }
        return text;
    }
}
