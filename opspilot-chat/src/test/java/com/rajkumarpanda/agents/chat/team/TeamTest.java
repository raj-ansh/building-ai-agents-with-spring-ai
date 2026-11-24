package com.rajkumarpanda.agents.chat.team;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.rajkumarpanda.agents.chat.IntentClassifier;
import com.rajkumarpanda.agents.chat.IntentClassifier.Intent;

/** The team's plumbing, with stub specialists and no model. */
class TeamTest {

    OrdersAgent orders = mock(OrdersAgent.class);
    PolicyAgent policy = mock(PolicyAgent.class);
    StockAgentClient stock = mock(StockAgentClient.class);
    CaseNotes notes = new CaseNotes();
    TeamTools team;

    @BeforeEach
    void setUp() {
        team = new TeamTools(2L, notes, orders, policy, stock);
    }

    @Test
    void everyDelegationIsWrittenToTheNotes() {
        when(orders.ask(eq(2L), anyString(), any()))
                .thenReturn("KRT-31107 is SHIPPED.");
        when(stock.ask(anyString())).thenReturn("3 in stock.");

        team.askOrdersAgent("Status of KRT-31107?");
        team.askStockAgent("Is the ceramic dinner set in stock?");

        assertThat(notes.notes()).extracting(CaseNotes.Note::agent)
                .containsExactly("orders", "stock");
        assertThat(notes.notes().get(1).answer()).isEqualTo("3 in stock.");
    }

    @Test
    void laterSpecialistsSeeTheFactsFoundSoFar() {
        notes.add(new CaseNotes.Note("orders", "q", "KRT-31107 is SHIPPED.",
                5));

        assertThat(notes.withFacts("Can it still be cancelled?"))
                .startsWith("Facts found so far by other agents:")
                .contains("- orders: KRT-31107 is SHIPPED.")
                .endsWith("Question: Can it still be cancelled?");
    }

    @Test
    void theCustomerComesFromCodeAndTheStockAgentGetsOnlyTheQuestion() {
        team.askOrdersAgent("Where is my order?");
        team.askStockAgent("Is the table lamp in stock?");

        verify(orders).ask(eq(2L), eq("Where is my order?"), any());
        verify(stock).ask("Is the table lamp in stock?");
    }

    @Test
    void aFailingSpecialistBecomesANoteNotAnException() {
        when(stock.ask(anyString())).thenThrow(new IllegalStateException(
                "The stock agent is not available: connection refused"));

        String answer = team.askStockAgent("Is the lamp in stock?");

        assertThat(answer).startsWith("The stock agent failed:");
        assertThat(notes.notes()).hasSize(1);
    }

    @Test
    void theHandoffDeskRoutesOnceAndTheSpecialistAnswers() {
        IntentClassifier classifier = mock(IntentClassifier.class);
        when(classifier.classify(anyString())).thenReturn(Intent.PRODUCT);
        when(stock.ask(anyString())).thenReturn("The lamp is out of stock.");
        HandoffDesk desk = new HandoffDesk(classifier, orders, policy, stock);

        TeamAnswer answer = desk.handle(1L, "Do you have the table lamp?");

        assertThat(answer.design()).isEqualTo("handoff to stock");
        assertThat(answer.answer()).isEqualTo("The lamp is out of stock.");
        verify(orders, never()).ask(any(), anyString(), any());
        verify(policy, never()).ask(anyString(), any());
    }
}
