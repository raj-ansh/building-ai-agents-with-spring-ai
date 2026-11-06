package com.rajkumarpanda.agents.rawloop;

import java.util.List;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Two read-only tools over a tiny in-memory order list.
 * Chapter 3 replaces the map with a real database.
 */
public final class KartlyTools {

    record Order(String id, String status, String item, String total,
            String carrier, String deliveredOn) {
    }

    private static final Map<String, Order> ORDERS = Map.of(
            "KRT-10482", new Order("KRT-10482", "DELIVERED",
                    "Table lamp", "49.00", "SwiftShip", "2026-11-03"),
            "KRT-20931", new Order("KRT-20931", "PAID",
                    "Cotton bedsheet set", "35.50", "none yet", "-"));

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private KartlyTools() {
    }

    public static List<Tool> all() {
        return List.of(findOrder(), getShippingStatus());
    }

    static Tool findOrder() {
        return new Tool(
                "findOrder",
                "Find a Kartly order by its ID, such as KRT-10482. "
                        + "Returns status, item and total price.",
                orderIdSchema(),
                input -> lookup(input, order -> "Order %s: status %s, "
                        .formatted(order.id(), order.status())
                        + "item '%s', total %s"
                                .formatted(order.item(), order.total())));
    }

    static Tool getShippingStatus() {
        return new Tool(
                "getShippingStatus",
                "Get the carrier and delivery date for a Kartly order.",
                orderIdSchema(),
                input -> lookup(input, order -> "Carrier %s, delivered %s"
                        .formatted(order.carrier(), order.deliveredOn())));
    }

    private static String lookup(JsonNode input,
            java.util.function.Function<Order, String> describe) {
        String id = input.path("orderId").asString("");
        Order order = ORDERS.get(id.trim().toUpperCase());
        if (order == null) {
            return "No order found with ID " + id;
        }
        return describe.apply(order);
    }

    private static JsonNode orderIdSchema() {
        return JSON.readTree("""
                {
                  "type": "object",
                  "properties": {
                    "orderId": {
                      "type": "string",
                      "description": "Kartly order ID, e.g. KRT-10482"
                    }
                  },
                  "required": ["orderId"]
                }
                """);
    }
}
