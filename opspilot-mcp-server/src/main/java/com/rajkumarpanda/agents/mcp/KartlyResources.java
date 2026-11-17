package com.rajkumarpanda.agents.mcp;

import org.springframework.ai.mcp.annotation.McpResource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.core.OrderService;

import tools.jackson.databind.json.JsonMapper;

/** Data the client application can attach to a conversation. */
@Component
public class KartlyResources {

    private final OrderService orders;
    private final String supportHours;
    private final JsonMapper json = JsonMapper.builder().build();

    public KartlyResources(OrderService orders,
            @Value("${opspilot.support.hours}") String supportHours) {
        this.orders = orders;
        this.supportHours = supportHours;
    }

    @McpResource(uri = "kartly://orders/{orderId}", name = "order",
            description = "One Kartly order as JSON",
            mimeType = "application/json")
    public String order(String orderId) {
        return orders.findOrder(orderId).map(json::writeValueAsString)
                .orElseThrow(() ->
                        new IllegalArgumentException("No order " + orderId));
    }

    @McpResource(uri = "kartly://support/hours", name = "support-hours",
            description = "When Kartly's human support team works")
    public String supportHours() {
        return supportHours;
    }
}
