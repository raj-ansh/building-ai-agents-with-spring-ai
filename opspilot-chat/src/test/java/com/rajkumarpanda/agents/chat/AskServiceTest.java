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
@SpringBootTest(properties = "spring.ai.model.chat=none")
@Import({ PostgresTestContainer.class, AskServiceTest.StubModel.class })
class AskServiceTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class StubModel {
        @Bean
        StubChatModel chatModel() {
            return new StubChatModel("Your table lamp was delivered.");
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
    void returnsTheAnswerAndTokenCounts() {
        AskResponse response = askService.ask(
                new AskRequest("Where is my lamp?", null, false));

        assertThat(response.answer())
                .isEqualTo("Your table lamp was delivered.");
        assertThat(response.model()).isEqualTo("stub-model");
        assertThat(response.inputTokens()).isEqualTo(120);
        assertThat(response.outputTokens()).isEqualTo(30);
    }

    @Test
    void sendsTheSystemPromptAndTheOrderFacts() {
        askService.ask(new AskRequest("Where is it?", "KRT-10482", false));

        var prompt = model.lastPrompt();
        assertThat(prompt.getSystemMessage().getText())
                .contains("You are OpsPilot");
        assertThat(prompt.getUserMessage().getText())
                .contains("Order KRT-10482 for Asha Rao", "Table lamp",
                        "status DELIVERED", "Customer question: Where is it?");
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
