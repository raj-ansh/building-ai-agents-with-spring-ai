package com.rajkumarpanda.agents.tools;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.core.OrderService;
import com.rajkumarpanda.agents.core.OrderSummary;

/**
 * Read-only order tools. The model chooses when to call them; the signed-in
 * customer always comes from the ToolContext, never from the model.
 */
@Component
public class OrderTools {

    /** ToolContext key for the signed-in customer's ID (a Long). */
    public static final String CUSTOMER_ID = "customerId";

    private static final Logger log =
            LoggerFactory.getLogger(OrderTools.class);

    private final OrderService orderService;
    private final ShippingService shippingService;

    public OrderTools(OrderService orderService,
            ShippingService shippingService) {
        this.orderService = orderService;
        this.shippingService = shippingService;
    }

    @Tool(name = "findOrder", description = """
            Look up one of the customer's Kartly orders by its order ID,
            such as KRT-10482. Returns the item, quantity, total price,
            status, carrier and dates. Use it whenever the customer asks
            about a specific order.""")
    public OrderSummary findOrder(
            @ToolParam(description = "The order ID, for example KRT-10482")
            String orderId,
            ToolContext context) {
        Long customerId = customerId(context);
        log.info("tool findOrder({}) for customer {}", orderId, customerId);
        return orderService.findOrderOfCustomer(orderId, customerId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    @Tool(name = "listMyOrders", description = """
            List all orders of the customer, newest first. Use it when the
            customer does not know the order ID, or asks about their
            orders in general.""")
    public List<OrderSummary> listMyOrders(ToolContext context) {
        Long customerId = customerId(context);
        log.info("tool listMyOrders() for customer {}", customerId);
        return orderService.ordersOfCustomer(customerId);
    }

    @Tool(name = "getShippingStatus", description = """
            Get the delivery status of one order from the carrier: not
            shipped yet, in transit with an estimated delivery date,
            delivered, or cancelled. Use it for questions such as "where
            is my parcel" or "when will it arrive".""")
    public ShipmentStatus getShippingStatus(
            @ToolParam(description = "The order ID, for example KRT-10482")
            String orderId,
            ToolContext context) {
        log.info("tool getShippingStatus({})", orderId);
        return shippingService.statusOf(findOrder(orderId, context));
    }

    private static Long customerId(ToolContext context) {
        Object id = context.getContext().get(CUSTOMER_ID);
        if (id instanceof Long customerId) {
            return customerId;
        }
        throw new IllegalStateException("No signed-in customer in context");
    }
}
