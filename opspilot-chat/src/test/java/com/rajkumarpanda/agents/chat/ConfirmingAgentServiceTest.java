package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static com.rajkumarpanda.agents.chat.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.rajkumarpanda.agents.core.RefundService;

/** The manual loop: stopping before a tool runs. */
@SpringBootTest(properties = {
        "spring.ai.model.chat=none",
        "spring.ai.model.embedding=none",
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
                agent.handle(1L, "Refund my broken lamp");

        assertThat(response.needsConfirmation()).isTrue();
        assertThat(response.answer())
                .contains("KRT-10482", "It arrived broken");
        assertThat(response.toolCalls()).containsExactly("requestRefund");
        assertThat(refunds.pending()).isEmpty(); // nothing happened
    }

    @Test
    void confirmingRunsExactlyTheStoredCall() {
        model.script(toolCall("requestRefund", REFUND_LAMP));
        UUID id = agent.handle(1L, "Refund my lamp").pendingCallId();
        int callsToTheModel = model.prompts.size();

        ConfirmingResponse response = agent.confirm(1L, id);

        assertThat(response.needsConfirmation()).isFalse();
        assertThat(model.prompts).hasSize(callsToTheModel); // not asked again
        assertThat(refunds.pending()).singleElement()
                .satisfies(p -> assertThat(p.orderId()).isEqualTo("KRT-10482"));
    }

    @Test
    void aConfirmationWorksOnlyOnce() {
        model.script(toolCall("requestRefund", REFUND_LAMP));
        UUID id = agent.handle(1L, "Refund my lamp").pendingCallId();
        agent.confirm(1L, id);

        assertThatThrownBy(() -> agent.confirm(1L, id))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aCustomerCannotConfirmAnotherCustomersCall() {
        model.script(toolCall("requestRefund", REFUND_LAMP));
        UUID id = agent.handle(1L, "Refund my lamp").pendingCallId();

        assertThatThrownBy(() -> agent.confirm(2L, id))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(refunds.pending()).isEmpty();
    }

    @Test
    void readOnlyToolsNeedNoConfirmation() {
        model.script(toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
                text("It was delivered."));

        ConfirmingResponse response =
                agent.handle(1L, "Where is my lamp?");

        assertThat(response.needsConfirmation()).isFalse();
        assertThat(response.toolCalls()).containsExactly("findOrder");
    }

    @Test
    void theLimitStillAppliesToTheManualLoop() {
        model.script(toolCall("listMyOrders", "{}"));

        ConfirmingResponse response = agent.handle(1L, "Loop forever");

        assertThat(response.answer()).isEqualTo(AgentService.GAVE_UP);
    }
}
