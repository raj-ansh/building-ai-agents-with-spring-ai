package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.DefaultResourceLoader;

import com.rajkumarpanda.agents.chat.IntentClassifier.Intent;
import com.rajkumarpanda.agents.chat.TicketTriage.Urgency;

class TriageServiceTest {

    static final String VALID = """
            {"intent": "REFUND", "urgency": "HIGH",
             "orderId": "KRT-10482",
             "summary": "Customer wants a refund for a broken lamp."}
            """;

    private final PromptLibrary prompts = new PromptLibrary(
            new DefaultResourceLoader(), new PromptProperties("v1"));

    private TriageService service(StubChatModel model) {
        return new TriageService(ChatClient.create(model), prompts);
    }

    @Test
    void mapsTheModelsJsonOntoARecord() {
        TicketTriage triage = service(new StubChatModel(VALID))
                .triage("My lamp KRT-10482 arrived broken. Refund me now!");

        assertThat(triage.intent()).isEqualTo(Intent.REFUND);
        assertThat(triage.urgency()).isEqualTo(Urgency.HIGH);
        assertThat(triage.orderId()).isEqualTo("KRT-10482");
    }

    @Test
    void putsTheSchemaInThePromptWhenTheModelHasNoNativeSupport() {
        StubChatModel model = new StubChatModel(VALID);
        service(model).triage("Where is my parcel?");

        String prompt = model.lastPrompt().getContents();
        assertThat(prompt).contains("\"orderId\"",
                "One sentence for the support team");
    }

    @Test
    void retriesWithTheErrorWhenTheJsonIsInvalid() {
        StubChatModel model = new StubChatModel(
                "Sure! The customer wants a refund.", VALID);

        TicketTriage triage = service(model).triage("Refund my lamp!");

        assertThat(triage.intent()).isEqualTo(Intent.REFUND);
        assertThat(model.prompts).hasSize(2);
        assertThat(model.prompts.get(1).getContents())
                .isNotEqualTo(model.prompts.get(0).getContents());
    }
}
