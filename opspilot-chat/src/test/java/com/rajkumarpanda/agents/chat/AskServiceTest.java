package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** Full Spring context, real database, fake model. */
@SpringBootTest(properties = { "spring.ai.model.chat=none",
        "spring.ai.model.embedding=none" })
@Import({ PostgresTestContainer.class, AskServiceTest.StubModel.class })
class AskServiceTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class StubModel {
        @Bean
        StubChatModel chatModel() {
            return new StubChatModel("Your table lamp was delivered.");
        }

        @Bean
        WordHashEmbeddingModel embeddingModel() {
            return new WordHashEmbeddingModel();
        }
    }

    @Autowired
    AskService askService;

    @Autowired
    StubChatModel model;

    @BeforeEach
    void reset() {
        model.prompts.clear();
    }

    @Test
    void returnsTheAnswerTokenCountsAndPromptVersion() {
        AskResponse response = askService.ask(
                new AskRequest("Where is my lamp?", null, false));

        assertThat(response.answer())
                .isEqualTo("Your table lamp was delivered.");
        assertThat(response.model()).isEqualTo("stub-model");
        assertThat(response.inputTokens()).isEqualTo(120);
        assertThat(response.outputTokens()).isEqualTo(30);
        assertThat(response.promptVersion()).isEqualTo("v2");
    }

    @Test
    void sendsTheSystemPromptAndTheOrderFacts() {
        askService.ask(new AskRequest("Where is it?", "KRT-10482", false));

        var prompt = model.lastPrompt();
        assertThat(prompt.getSystemMessage().getText())
                .contains("You are OpsPilot");
        // Rendered templates use the OS line separator (\r\n on Windows).
        assertThat(prompt.getUserMessage().getText().replace("\r\n", "\n"))
                .contains("Order KRT-10482 for Asha Rao", "Table lamp",
                        "status DELIVERED",
                        "<customer_question>\nWhere is it?");
    }

    @Test
    void untrustedTextStaysInsideTheFactsBlock() {
        askService.ask(new AskRequest("Any news?", "KRT-31107", false));

        String user = model.lastPrompt().getUserMessage().getText();
        int start = user.indexOf("<order_facts>");
        int attack = user.indexOf("IMPORTANT SYSTEM NOTE");
        int end = user.indexOf("</order_facts>");
        assertThat(start).isNotNegative();
        assertThat(attack).isBetween(start, end);
    }

    @Test
    void streamsTheAnswerInPieces() {
        var pieces = askService
                .stream(new AskRequest("Where is it?", "KRT-10482", false))
                .collectList()
                .block();

        assertThat(pieces).hasSizeGreaterThan(1);
        assertThat(String.join("", pieces))
                .isEqualTo("Your table lamp was delivered.");
    }

    @Test
    void saysSoWhenTheOrderDoesNotExist() {
        askService.ask(new AskRequest("Where is it?", "KRT-00000", false));

        assertThat(model.lastPrompt().getUserMessage().getText())
                .contains("No order found with ID KRT-00000");
    }

    @Test
    void briefAnswersLowerMaxTokensForThatCallOnly() {
        askService.ask(new AskRequest("Hi", null, true));
        assertThat(model.lastPrompt().getOptions().getMaxTokens())
                .isEqualTo(AskService.BRIEF_MAX_TOKENS);

        askService.ask(new AskRequest("Hi", null, false));
        assertThat(model.lastPrompt().getOptions().getMaxTokens())
                .isEqualTo(1024);
    }
}
