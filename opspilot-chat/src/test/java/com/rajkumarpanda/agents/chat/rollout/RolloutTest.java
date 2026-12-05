package com.rajkumarpanda.agents.chat.rollout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rajkumarpanda.agents.chat.AgentResponse;
import com.rajkumarpanda.agents.chat.PostgresTestContainer;
import com.rajkumarpanda.agents.chat.observe.FakeClaude;
import com.rajkumarpanda.agents.chat.rollout.HandoverLog.Handover;
import com.rajkumarpanda.agents.chat.security.SignedIn;
import com.rajkumarpanda.agents.core.RefundService;
import com.rajkumarpanda.agents.memory.ConversationIds;
import com.rajkumarpanda.agents.tools.SupportTools;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;

/** Shadow mode with the real application and a fake Claude. */
@SpringBootTest(properties = { "spring.ai.model.chat=anthropic",
        "spring.ai.model.embedding=none",
        "spring.ai.anthropic.api-key=not-a-real-key",
        "opspilot.rollout.live-percent=0", "opspilot.rollout.shadow=true",
        "management.otlp.metrics.export.enabled=false",
        "management.tracing.export.enabled=false" })
@AutoConfigureMockMvc
@Import(PostgresTestContainer.class)
class RolloutTest {

    static final FakeClaude claude = new FakeClaude();

    @DynamicPropertySource
    static void fakeClaude(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.anthropic.base-url", claude::url);
    }

    @AfterAll
    static void stop() {
        claude.close();
    }

    @MockitoBean
    EmbeddingModel embeddings;

    @Autowired
    RolloutService rollout;

    @Autowired
    HandoverLog handovers;

    @Autowired
    ChatMemory memory;

    @Autowired
    RefundService refunds;

    @Autowired
    MeterRegistry meters;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MockMvc mvc;

    @BeforeEach
    void clean() {
        claude.reset();
        meters.clear();
        jdbc.sql("DELETE FROM handover").update();
    }

    /** The draft is written in the background; wait for it. */
    Handover draftOf(long customerId) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            List<Handover> found = handovers.waiting().stream()
                    .filter(h -> h.customerId() == customerId
                            && h.draft() != null)
                    .toList();
            if (!found.isEmpty()) {
                return found.getFirst();
            }
            Thread.sleep(100);
        }
        throw new AssertionError("No draft after 10 s");
    }

    @Test
    void aCustomerOutsideTheRolloutGetsAPersonAndStaffGetADraft()
            throws Exception {
        claude.text("Your lamp was delivered on Monday.", 900, 0, 0, 12);
        String id = ConversationIds.newConversation();

        AgentResponse answer = rollout.send(1L, id, "Where is my lamp?");

        assertThat(answer.answer()).isEqualTo(SupportTools.HANDOVER_MESSAGE);
        assertThat(draftOf(1L).draft())
                .isEqualTo("Your lamp was delivered on Monday.");
        // The customer never saw the draft, so their memory has none.
        assertThat(memory.get(ConversationIds.memoryId(1L, id))).isEmpty();
    }

    @Test
    void aRehearsalAsksForARefundButDoesNotCreateOne() throws Exception {
        int before = refunds.pending().size();
        claude.toolUse("requestRefund",
                "{\"orderId\": \"KRT-10482\", \"reason\": \"It broke\"}",
                900, 0, 0, 40);
        claude.text("I have passed your refund request on.", 1000, 0, 0, 12);

        rollout.send(1L, ConversationIds.newConversation(),
                "My lamp broke, I want my money back.");

        Handover handover = draftOf(1L);
        assertThat(handover.wantedTools())
                .startsWith("requestRefund").contains("KRT-10482");
        assertThat(refunds.pending()).hasSize(before);
        // Shadow calls cost money too, under their own feature tag.
        assertThat(meters.find("opspilot.ai.cost.usd")
                .tag("opspilot.feature", "shadow").counters())
                .extracting(Counter::count).isNotEmpty()
                .allMatch(usd -> usd > 0);
    }

    @Test
    void staffJudgeTheDraftsAndOnlyStaffMay() throws Exception {
        claude.text("Your lamp was delivered on Monday.", 900, 0, 0, 12);
        rollout.send(1L, ConversationIds.newConversation(), "Lamp?");
        long id = draftOf(1L).id();

        mvc.perform(get("/api/staff/handovers").with(SignedIn.customer(1)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/staff/handovers/" + id + "/review")
                .with(SignedIn.staff())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fitToSend\": true}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/staff/handovers/summary")
                .with(SignedIn.staff()))
                .andExpect(jsonPath("$.reviewed").value(1))
                .andExpect(jsonPath("$.fitToSend").value(1));
    }

    @Test
    void theInventoryListsWhatTheAgentMayDoForAdministratorsOnly()
            throws Exception {
        mvc.perform(get("/actuator/agents"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/agents").with(SignedIn.admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("claude-sonnet-5-5"))
                .andExpect(jsonPath(
                        "$.tools[?(@.name == 'requestRefund')].acts")
                        .value(true))
                .andExpect(jsonPath(
                        "$.tools[?(@.name == 'findOrder')].acts")
                        .value(false))
                .andExpect(jsonPath("$.rollout.livePercent").value(0));
    }
}
