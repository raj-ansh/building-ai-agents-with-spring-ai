package com.rajkumarpanda.agents.chat.observe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.rajkumarpanda.agents.chat.AgentResponse;
import com.rajkumarpanda.agents.chat.ConversationService;
import com.rajkumarpanda.agents.chat.PostgresTestContainer;
import com.rajkumarpanda.agents.memory.ConversationIds;
import com.rajkumarpanda.agents.memory.CustomerPreferences;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationView;
import tools.jackson.databind.JsonNode;

/** The real Anthropic chat model against a fake server on localhost. */
@SpringBootTest(properties = { "spring.ai.model.chat=anthropic",
        "spring.ai.model.embedding=none",
        "spring.ai.anthropic.api-key=not-a-real-key",
        "management.otlp.metrics.export.enabled=false",
        "management.tracing.export.enabled=false" })
@Import({ PostgresTestContainer.class, ObservabilityTest.Spans.class })
class ObservabilityTest {

    static final FakeClaude claude = new FakeClaude();

    @DynamicPropertySource
    static void fakeClaude(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.anthropic.base-url", claude::url);
    }

    @AfterAll
    static void stop() {
        claude.close();
    }

    /** Records every finished span as "parent > name". */
    @TestConfiguration(proxyBeanMethods = false)
    static class Spans implements ObservationHandler<Observation.Context> {

        static final List<String> ended = new CopyOnWriteArrayList<>();

        @Override
        public void onStop(Observation.Context context) {
            ObservationView parent = context.getParentObservation();
            ended.add((parent == null ? "-"
                    : parent.getContextView().getContextualName()) + " > "
                    + context.getContextualName());
        }

        @Override
        public boolean supportsContext(Observation.Context context) {
            return true;
        }
    }

    @MockitoBean
    EmbeddingModel embeddings;

    @Autowired
    ConversationService conversations;

    @Autowired
    CustomerPreferences preferences;

    @Autowired
    MeterRegistry meters;

    @BeforeEach
    void clean() {
        claude.reset();
        meters.clear();
        Spans.ended.clear();
    }

    /** Two model calls: 1 writes the cache, 2 reads it. */
    AgentResponse askAboutTheLamp() {
        claude.toolUse("findOrder", "{\"orderId\": \"KRT-10482\"}",
                50, 2000, 0, 60);
        claude.text("Your lamp was delivered.", 250, 0, 2000, 30);
        return conversations.send(1L, ConversationIds.newConversation(),
                "Where is my lamp KRT-10482?");
    }

    double sum(String meter, String... tags) {
        return meters.find(meter).tags(tags).counters().stream()
                .mapToDouble(Counter::count).sum();
    }

    @Test
    void everyModelCallOfTheLoopIsCounted() {
        AgentResponse response = askAboutTheLamp();

        // 2,050 in the first call, 2,250 in the second.
        assertThat(sum("gen_ai.client.token.usage",
                "gen_ai.token.type", "input")).isEqualTo(4300);
        assertThat(sum("gen_ai.client.token.usage",
                "gen_ai.token.type", "output")).isEqualTo(90);
        // The answer's usage is the sum of the loop, too.
        assertThat(response.inputTokens()).isEqualTo(4300);
        assertThat(response.outputTokens()).isEqualTo(90);
    }

    @Test
    void costUsesTheFourPrices() {
        askAboutTheLamp();

        // Fresh 300 x $2, written 2,000 x $2.50, read 2,000 x $0.10,
        // output 90 x $10, all per million tokens.
        assertThat(sum("opspilot.ai.cost.usd",
                "opspilot.feature", "conversation",
                "opspilot.prompts.version", "v2"))
                .isCloseTo(0.0067, within(1e-9));
        assertThat(sum("opspilot.ai.unpriced.calls")).isZero();
    }

    @Test
    void theToolCallIsASpanBetweenTwoModelCalls() {
        askAboutTheLamp();

        assertThat(Spans.ended).filteredOn(s -> s.contains("> chat ")
                || s.contains("> execute_tool"))
                .extracting(s -> s.substring(s.indexOf("> ") + 2))
                .containsExactly("chat claude-sonnet-5-5",
                        "execute_tool findOrder",
                        "chat claude-sonnet-5-5");
    }

    @Test
    void aFailedToolCallIsVisibleInTheMetrics() {
        claude.toolUse("findOrder", "{\"orderId\": \"KRT-99999\"}",
                50, 0, 0, 60);
        claude.text("Please check the order ID.", 250, 0, 0, 30);
        conversations.send(1L, ConversationIds.newConversation(),
                "Where is my order KRT-99999?");

        assertThat(meters.find("spring.ai.tool").timers())
                .singleElement()
                .satisfies(t -> assertThat(t.getId().getTag("error"))
                        .isNotNull().isNotEqualTo("none"));
        // The model still gets the message and can explain it.
        assertThat(claude.requests.get(1).toString())
                .contains("No order KRT-99999 found");
    }

    @Test
    void theCachedPartIsTheSameForEveryCustomer() {
        preferences.remember(3L, "DELIVERY_SLOT", "EVENING");
        claude.text("Hello.", 50, 2000, 0, 5);
        conversations.send(3L, ConversationIds.newConversation(), "Hi");
        preferences.remember(2L, "DELIVERY_SLOT", "MORNING");
        claude.text("Hello.", 50, 0, 2000, 5);
        conversations.send(2L, ConversationIds.newConversation(), "Hi");

        JsonNode mei = claude.requests.get(0);
        JsonNode daniel = claude.requests.get(1);
        // The same tools and the same first system block...
        assertThat(mei.get("tools")).isEqualTo(daniel.get("tools"));
        assertThat(mei.get("system").get(0))
                .isEqualTo(daniel.get("system").get(0));
        // ...which end with the two cache breakpoints.
        JsonNode tools = mei.get("tools");
        assertThat(tools.get(tools.size() - 1).has("cache_control"))
                .isTrue();
        assertThat(mei.get("system").get(0).has("cache_control")).isTrue();
        // What differs per customer comes after them, uncached.
        assertThat(mei.get("system").get(1).toString())
                .contains("EVENING").doesNotContain("cache_control");
        assertThat(daniel.get("system").get(1).toString())
                .contains("MORNING");
    }

    @Test
    void aCustomerWithoutNotesGetsTheSameCachedBlock() {
        claude.text("Hello.", 50, 2000, 0, 5);
        conversations.send(1L, ConversationIds.newConversation(), "Hi");
        preferences.remember(3L, "DELIVERY_SLOT", "EVENING");
        claude.text("Hello.", 50, 0, 2000, 5);
        conversations.send(3L, ConversationIds.newConversation(), "Hi");

        JsonNode without = claude.requests.get(0).get("system");
        assertThat(without.size()).isEqualTo(1);
        assertThat(without.get(0)).isEqualTo(
                claude.requests.get(1).get("system").get(0));
    }
}
