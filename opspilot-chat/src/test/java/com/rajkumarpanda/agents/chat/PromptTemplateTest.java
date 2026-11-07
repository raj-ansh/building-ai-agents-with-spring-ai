package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.template.st.StTemplateRenderer;

/** How Spring AI renders {placeholders}, and two ways it bites. */
class PromptTemplateTest {

    @Test
    void fillsPlaceholders() {
        PromptTemplate template = PromptTemplate.builder()
                .template("Hello {name}, your order is {status}.")
                .build();

        String text = template.render(
                Map.of("name", "Asha", "status", "DELIVERED"));

        assertThat(text).isEqualTo("Hello Asha, your order is DELIVERED.");
    }

    @Test
    void newlinesBecomeTheOperatingSystemLineSeparator() {
        String text = PromptTemplate.builder()
                .template("line one\nline {n}")
                .build()
                .render(Map.of("n", "two"));

        assertThat(text).isEqualTo(
                "line one" + System.lineSeparator() + "line two");
    }

    @Test
    void failsFastWhenAVariableIsMissing() {
        PromptTemplate template = PromptTemplate.builder()
                .template("Hello {name}, your order is {status}.")
                .build();

        assertThatThrownBy(() -> template.render(Map.of("name", "Asha")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("status");
    }

    @Test
    void jsonInATemplateNeedsOtherDelimiters() {
        String withJson = "Reply as JSON like {\"intent\": \"REFUND\"}. "
                + "Message: <message>";

        // With the default { } delimiters the JSON looks like a variable.
        assertThatThrownBy(() -> PromptTemplate.builder()
                .template(withJson).build()
                .render(Map.of("message", "Hi")))
                .isInstanceOf(RuntimeException.class);

        // With < > delimiters, braces are plain text.
        PromptTemplate template = PromptTemplate.builder()
                .template(withJson)
                .renderer(StTemplateRenderer.builder()
                        .startDelimiterToken('<')
                        .endDelimiterToken('>')
                        .build())
                .build();
        assertThat(template.render(Map.of("message", "Hi")))
                .endsWith("{\"intent\": \"REFUND\"}. Message: Hi");
    }
}
