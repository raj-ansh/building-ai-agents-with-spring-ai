package com.rajkumarpanda.agents.chat.inbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.io.DefaultResourceLoader;

import com.rajkumarpanda.agents.chat.PolicyAssistant;
import com.rajkumarpanda.agents.chat.PromptLibrary;
import com.rajkumarpanda.agents.chat.PromptProperties;
import com.rajkumarpanda.agents.chat.inbox.InboxResult.Route;
import com.rajkumarpanda.agents.core.OrderService;
import com.rajkumarpanda.agents.core.OrderStatus;
import com.rajkumarpanda.agents.core.OrderSummary;

/** The workflow's path and decisions, with a model that plays roles. */
class InboxWorkflowTest {

    static final OrderSummary LAMP = new OrderSummary("KRT-10482",
            "Asha Rao", "Table lamp", 1, new BigDecimal("49.00"),
            OrderStatus.DELIVERED, "SwiftShip", LocalDate.of(2026, 10, 28),
            LocalDate.of(2026, 11, 3), null);

    /** Answers by step, recognised by the step's system prompt. */
    static class RoleModel implements ChatModel {
        String intent = "DELIVERY";
        String draft = "Your lamp KRT-10482 was delivered on 3 November.";
        List<String> promiseVotes = List.of("NONE");
        String factVerdict = "SUPPORTED";
        /** If set, the fact check answers these in turn (last repeats). */
        List<String> factVerdicts;
        String revised = "Your lamp KRT-10482 arrived on 3 November.";
        final AtomicInteger factCalls = new AtomicInteger();
        /** If true, every revision is different (round number added). */
        boolean newTextEachRound;
        final AtomicInteger reviseCalls = new AtomicInteger();
        long checkDelayMillis = 0;
        final AtomicInteger promiseCalls = new AtomicInteger();

        @Override
        public ChatResponse call(Prompt prompt) {
            String system = prompt.getSystemMessage().getText();
            String answer;
            if (system.contains("You sort messages")) {
                answer = intent;
            } else if (system.contains("may not promise")) {
                pause();
                int i = promiseCalls.getAndIncrement();
                answer = promiseVotes.get(Math.min(i, promiseVotes.size() - 1));
            } else if (system.contains("Compare it with the facts")) {
                pause();
                int i = factCalls.getAndIncrement();
                answer = factVerdicts == null ? factVerdict
                        : factVerdicts.get(Math.min(i, factVerdicts.size() - 1));
            } else if (system.contains("You improve a reply")) {
                int round = reviseCalls.incrementAndGet();
                answer = newTextEachRound ? revised + " (" + round + ")"
                        : revised;
            } else {
                answer = draft;
            }
            return new ChatResponse(
                    List.of(new Generation(new AssistantMessage(answer))),
                    ChatResponseMetadata.builder().model("role-model")
                            .usage(new DefaultUsage(100, 10)).build());
        }

        private void pause() {
            try {
                Thread.sleep(checkDelayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    final RoleModel model = new RoleModel();
    final OrderService orders = mock(OrderService.class);

    InboxWorkflow workflow(Duration checkTimeout) {
        return workflow(checkTimeout, 0, 6000);
    }

    InboxWorkflow workflow(Duration checkTimeout, int reviseRounds,
            int tokenBudget) {
        ChatClient chatClient = ChatClient.create(model);
        DefaultResourceLoader resources = new DefaultResourceLoader();
        PromptLibrary prompts = new PromptLibrary(resources,
                new PromptProperties("v2"));
        InboxProperties props = new InboxProperties(null, null, null, 3,
                checkTimeout, reviseRounds, tokenBudget);
        return new InboxWorkflow(new InboxRouter(chatClient, prompts, props),
                orders, mock(PolicyAssistant.class),
                new ReplyDrafter(chatClient, prompts, props),
                new ReplyChecks(chatClient, resources, props),
                new ReplyReviser(chatClient, resources, props), props);
    }

    InboxResult revising(int rounds, int budget) {
        when(orders.findOrderOfCustomer("KRT-10482", 1L))
                .thenReturn(Optional.of(LAMP));
        return workflow(Duration.ofSeconds(10), rounds, budget)
                .handle(1L, "Has my lamp KRT-10482 arrived?");
    }

    static List<String> names(InboxResult result) {
        return result.steps().stream().map(Step::name).toList();
    }

    InboxResult handle(String message) {
        return workflow(Duration.ofSeconds(10)).handle(1L, message);
    }

    @Test
    void aCheckedReplyAboutAKnownOrderIsSent() {
        when(orders.findOrderOfCustomer("KRT-10482", 1L))
                .thenReturn(Optional.of(LAMP));

        InboxResult result = handle("Has my lamp KRT-10482 arrived?");

        assertThat(result.route()).isEqualTo(Route.SEND_REPLY);
        // The checks run in parallel, so they finish in any order.
        assertThat(result.steps()).extracting(Step::name)
                .containsExactlyInAnyOrder("route", "look up order", "draft",
                        "promise vote 1", "promise vote 2", "promise vote 3",
                        "fact check");
        assertThat(result.totalTokens()).isEqualTo(6 * 110);
    }

    @Test
    void withoutAnOrderIdTheCustomerIsAskedForOne() {
        InboxResult result = handle("Where is my parcel?");

        assertThat(result.route()).isEqualTo(Route.ASK_FOR_ORDER_ID);
        assertThat(result.reply()).isEqualTo(InboxWorkflow.ASK_FOR_ORDER_ID);
        assertThat(result.steps()).extracting(Step::name)
                .containsExactly("route");
    }

    @Test
    void findsOrderIdsAsCustomersWriteThem() {
        assertThat(InboxWorkflow.orderIdIn("lamp krt-10482 broken"))
                .contains("KRT-10482");
        assertThat(InboxWorkflow.orderIdIn("order KRT10482"))
                .contains("KRT-10482");
        assertThat(InboxWorkflow.orderIdIn("order KRT-104821")).isEmpty();
        assertThat(InboxWorkflow.orderIdIn("no order")).isEmpty();
    }

    @Test
    void anOrderOfAnotherCustomerGoesToStaffWithoutADraft() {
        model.intent = "REFUND";
        when(orders.findOrderOfCustomer(anyString(), anyLong()))
                .thenReturn(Optional.empty());

        InboxResult result = handle("Refund KRT-31107 please.");

        assertThat(result.route()).isEqualTo(Route.STAFF);
        assertThat(result.reply()).isNull();
        assertThat(result.reasons().getFirst()).contains("not found");
    }

    @Test
    void productQuestionsGoToStaff() {
        model.intent = "PRODUCT";

        assertThat(handle("Is the lamp available in blue?").route())
                .isEqualTo(Route.STAFF);
    }

    @Test
    void aMajorityOfPromiseVotesStopsTheReply() {
        when(orders.findOrderOfCustomer("KRT-10482", 1L))
                .thenReturn(Optional.of(LAMP));
        model.promiseVotes = List.of("PROMISE", "PROMISE", "NONE");

        InboxResult result = handle("Has my lamp KRT-10482 arrived?");

        assertThat(result.route()).isEqualTo(Route.STAFF);
        assertThat(result.reply()).isEqualTo(model.draft);
        assertThat(result.reasons()).containsExactly(
                "2 of 3 votes: the reply may promise something");
    }

    @Test
    void oneVoteAloneDoesNotStopTheReply() {
        when(orders.findOrderOfCustomer("KRT-10482", 1L))
                .thenReturn(Optional.of(LAMP));
        model.promiseVotes = List.of("PROMISE", "NONE", "NONE");

        assertThat(handle("Has my lamp KRT-10482 arrived?").route())
                .isEqualTo(Route.SEND_REPLY);
    }

    @Test
    void aReplyAboutAnotherOrderIsStoppedByCode() {
        when(orders.findOrderOfCustomer("KRT-10482", 1L))
                .thenReturn(Optional.of(LAMP));
        model.draft = "Your order KRT-20931 has shipped.";

        InboxResult result = handle("Has my lamp KRT-10482 arrived?");

        assertThat(result.reasons())
                .contains("mentions another order: KRT-20931");
    }

    @Test
    void theChecksRunAtTheSameTime() {
        when(orders.findOrderOfCustomer("KRT-10482", 1L))
                .thenReturn(Optional.of(LAMP));
        InboxWorkflow workflow = workflow(Duration.ofSeconds(10));
        workflow.handle(1L, "Has my lamp KRT-10482 arrived?"); // warm-up
        model.checkDelayMillis = 500;

        long start = System.nanoTime();
        workflow.handle(1L, "Has my lamp KRT-10482 arrived?");
        long millis = (System.nanoTime() - start) / 1_000_000;

        // Four checks of 500 ms each: one after another would take 2 s.
        assertThat(millis).isLessThan(1_500);
    }

    @Test
    void aCheckThatIsTooSlowCountsAsFailed() {
        when(orders.findOrderOfCustomer("KRT-10482", 1L))
                .thenReturn(Optional.of(LAMP));
        model.checkDelayMillis = 2_000;

        InboxResult result = workflow(Duration.ofMillis(200))
                .handle(1L, "Has my lamp KRT-10482 arrived?");

        assertThat(result.route()).isEqualTo(Route.STAFF);
        assertThat(result.reasons()).anyMatch(r -> r.contains("TIMEOUT"));
    }

    @Test
    void aRevisedDraftThatPassesIsSent() {
        model.factVerdicts = List.of("UNSUPPORTED: wrong date", "SUPPORTED");

        InboxResult result = revising(2, 6000);

        assertThat(result.route()).isEqualTo(Route.SEND_REPLY);
        assertThat(result.reply()).isEqualTo(model.revised);
        assertThat(names(result)).containsOnlyOnce("revise 1")
                .doesNotContain("revise 2");
    }

    @Test
    void theLoopEndsAfterTheLastRound() {
        model.factVerdict = "UNSUPPORTED: still wrong";
        model.newTextEachRound = true;

        InboxResult result = revising(2, 6000);

        assertThat(result.route()).isEqualTo(Route.STAFF);
        assertThat(names(result)).contains("revise 1", "revise 2")
                .doesNotContain("revise 3");
    }

    @Test
    void aRevisionWithoutChangeEndsTheLoop() {
        model.factVerdict = "UNSUPPORTED: wrong date";
        model.revised = model.draft;

        InboxResult result = revising(2, 6000);

        assertThat(names(result)).contains("revise 1")
                .doesNotContain("revise 2");
    }

    @Test
    void aRewriteThatEchoesTheInputEndsTheLoop() {
        model.factVerdict = "UNSUPPORTED: wrong date";
        model.revised = "<facts>\nOrder KRT-10482 ...\n</facts> Sorry!";

        InboxResult result = revising(2, 6000);

        assertThat(result.route()).isEqualTo(Route.STAFF);
        assertThat(result.reply()).isEqualTo(model.draft);
        assertThat(names(result)).contains("revise 1")
                .doesNotContain("revise 2");
    }

    @Test
    void noRevisionBeyondTheTokenBudget() {
        model.factVerdict = "UNSUPPORTED: wrong date";

        // Route, draft and four checks already cost 660 tokens.
        InboxResult result = revising(2, 500);

        assertThat(result.route()).isEqualTo(Route.STAFF);
        assertThat(names(result)).doesNotContain("revise 1");
    }

    @Test
    void aCheckThatTimedOutIsNotRevised() {
        assertThat(InboxWorkflow.fixable(List.of("fact check: TIMEOUT")))
                .isFalse();
        assertThat(InboxWorkflow.fixable(List.of("fact check: UNSUPPORTED")))
                .isTrue();
        assertThat(InboxWorkflow.fixable(List.of())).isFalse();
    }
}
