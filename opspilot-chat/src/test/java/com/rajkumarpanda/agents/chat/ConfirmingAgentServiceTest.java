package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static com.rajkumarpanda.agents.chat.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.rajkumarpanda.agents.core.RefundService;

/** The manual loop: stopping before a tool runs. */
@SpringBootTest(properties = {
        "spring.ai.model.chat=none",
        "spring.ai.tools.limits.max-total-tool-calls=3" })
@Import({ PostgresTestContainer.class, AgentServiceTest.Model.class })
@Transactional
class ConfirmingAgentServiceTest {

    static final String REFUND_LAMP = """
            {"orderId": "KRT-10482", "reason": "It arrived broken"}""";

    @Autowired
    ConfirmingAgentService agent;

    @Autowired
    ScriptedChatModel model;

    @Autowired
    RefundService refunds;

    @Test
    void stopsBeforeASensitiveToolRuns() {
        model.script(toolCall("requestRefund", REFUND_LAMP));

        ConfirmingResponse response =
                agent.handle(1L, "Refund my broken lamp", false);

        assertThat(response.needsConfirmation()).isTrue();
        assertThat(response.answer())
                .isEqualTo(ConfirmingAgentService.PLEASE_CONFIRM);
        assertThat(response.toolCalls()).containsExactly("requestRefund");
        assertThat(refunds.pending()).isEmpty(); // nothing happened
    }

    @Test
    void runsTheToolOnceTheCustomerConfirms() {
        model.script(toolCall("requestRefund", REFUND_LAMP),
                text("Your request is waiting for review."));

        ConfirmingResponse response =
                agent.handle(1L, "Yes, refund my broken lamp", true);

        assertThat(response.needsConfirmation()).isFalse();
        assertThat(response.answer()).contains("waiting for review");
        assertThat(refunds.pending()).singleElement()
                .satisfies(p -> assertThat(p.orderId()).isEqualTo("KRT-10482"));
    }

    @Test
    void readOnlyToolsNeedNoConfirmation() {
        model.script(toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
                text("It was delivered."));

        ConfirmingResponse response =
                agent.handle(1L, "Where is my lamp?", false);

        assertThat(response.needsConfirmation()).isFalse();
        assertThat(response.toolCalls()).containsExactly("findOrder");
    }

    @Test
    void theLimitStillAppliesToTheManualLoop() {
        model.script(toolCall("listMyOrders", "{}"));

        ConfirmingResponse response = agent.handle(1L, "Loop forever", false);

        assertThat(response.answer()).isEqualTo(AgentService.GAVE_UP);
    }
}
