package com.rajkumarpanda.agents.chat.guard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

/** Every tool call leaves one audit line, without the customer's card. */
class AuditedToolCallbackTest {

    ListAppender<ILoggingEvent> lines = new ListAppender<>();
    Logger audit = (Logger) LoggerFactory.getLogger("opspilot.audit");

    @BeforeEach
    void listen() {
        lines.start();
        audit.addAppender(lines);
    }

    @AfterEach
    void stop() {
        audit.detachAppender(lines);
    }

    @Test
    void aCallIsLoggedWithTheCustomerAndARedactedInput() {
        new AuditedToolCallback(tool(false)).call(
                "{\"note\": \"card 4111 1111 1111 1111\"}",
                new ToolContext(Map.of("customerId", 2L)));

        assertThat(lines.list).singleElement().satisfies(line ->
                assertThat(line.getFormattedMessage())
                        .contains("tool=requestRefund", "customer=2",
                                "outcome=ok", "[CARD]")
                        .doesNotContain("4111"));
    }

    @Test
    void aFailedCallIsLoggedAndStillFails() {
        assertThatThrownBy(() -> new AuditedToolCallback(tool(true))
                .call("{}", new ToolContext(Map.of("customerId", 3L))))
                .hasMessage("no such order");

        assertThat(lines.list).singleElement().satisfies(line ->
                assertThat(line.getFormattedMessage())
                        .contains("outcome=error", "no such order"));
    }

    static ToolCallback tool(boolean fails) {
        return new ToolCallback() {
            @Override
            public ToolDefinition getToolDefinition() {
                return ToolDefinition.builder().name("requestRefund")
                        .description("d").inputSchema("{}").build();
            }

            @Override
            public String call(String input) {
                if (fails) {
                    throw new IllegalArgumentException("no such order");
                }
                return "requested";
            }

            @Override
            public String call(String input, ToolContext context) {
                return call(input);
            }
        };
    }
}
