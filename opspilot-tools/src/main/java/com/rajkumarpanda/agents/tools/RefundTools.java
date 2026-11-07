package com.rajkumarpanda.agents.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.core.RefundRequest;
import com.rajkumarpanda.agents.core.RefundService;

/** The first tool that changes data, so it can only ask, never pay. */
@Component
public class RefundTools {

    private static final Logger log =
            LoggerFactory.getLogger(RefundTools.class);

    private final RefundService refundService;

    public RefundTools(RefundService refundService) {
        this.refundService = refundService;
    }

    @Tool(name = "requestRefund", description = """
            Ask for a refund of a delivered order. This only creates a
            request: a staff member must approve it, so never tell the
            customer the money has been refunded. Safe to call twice. The
            amount is always the order total.""")
    public RefundRequest requestRefund(
            @ToolParam(description = "The order ID, for example KRT-10482")
            String orderId,
            @ToolParam(description = "Why the customer wants a refund, "
                    + "in one short sentence")
            String reason,
            ToolContext context) {
        Long customerId = OrderTools.customerId(context);
        log.info("tool requestRefund({}) for customer {}", orderId, customerId);
        return refundService.request(orderId, customerId, reason);
    }
}
