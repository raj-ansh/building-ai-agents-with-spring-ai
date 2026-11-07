package com.rajkumarpanda.agents.chat;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.function.FunctionToolCallback;

/** A pretend back office: 10 areas x 3 actions = 30 tools. */
final class ToolCatalog {

    private static final String[] AREAS = {
        "GiftCard", "LoyaltyPoints", "WarehouseStock", "SupplierInvoice",
        "StoreCredit", "DeliverySlot", "ProductReview", "PriceAlert",
        "Wishlist", "ReturnLabel" };

    private ToolCatalog() {
    }

    static List<ToolCallback> tools() {
        List<ToolCallback> tools = new ArrayList<>();
        for (String area : AREAS) {
            String words = area.replaceAll("([a-z])([A-Z])", "$1 $2")
                    .toLowerCase();
            tools.add(tool("get" + area, "Show the customer's " + words
                    + " details, including current status and history."));
            tools.add(tool("update" + area, "Change the customer's " + words
                    + " details. Use only after the customer agrees."));
            tools.add(tool("list" + area, "List every " + words
                    + " entry for the customer, newest first."));
        }
        return tools;
    }

    private static ToolCallback tool(String name, String description) {
        return FunctionToolCallback.builder(name, () -> {
            System.out.println("EXPERIMENT tool called: " + name);
            return name + " returned the value 120";
        })
                .description(description)
                .inputType(Void.class)
                .build();
    }
}
