package com.rajkumarpanda.agents.chat.aws;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.bedrock.converse.BedrockProxyChatModel;
import org.springframework.ai.bedrock.titan.BedrockTitanEmbeddingModel;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.rajkumarpanda.agents.chat.ConversationService;
import com.rajkumarpanda.agents.chat.PostgresTestContainer;
import com.rajkumarpanda.agents.memory.ConversationIds;
import com.rajkumarpanda.agents.memory.CustomerPreferences;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.apache5.Apache5HttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.ThrottlingException;
import tools.jackson.databind.JsonNode;

/**
 * The aws profile, without AWS: Spring AI's real Bedrock chat model and
 * the real AWS SDK, sending to a fake Converse API on localhost.
 */
@SpringBootTest(properties = { "DB_HOST=unused", "DB_PASSWORD=unused",
        "management.otlp.metrics.export.enabled=false",
        "management.tracing.export.enabled=false" })
@ActiveProfiles("aws")
@AutoConfigureMockMvc
@Import({ PostgresTestContainer.class, BedrockTest.FakeEndpoint.class })
class BedrockTest {

    static final FakeBedrock bedrock = new FakeBedrock();

    /** Spring AI uses this client instead of building its own. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FakeEndpoint {

        @Bean
        BedrockRuntimeClient bedrockRuntimeClient() {
            return BedrockRuntimeClient.builder()
                    .endpointOverride(URI.create(bedrock.url()))
                    .region(Region.US_EAST_1)
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create("test", "test")))
                    .httpClient(Apache5HttpClient.create())
                    .build();
        }
    }

    @AfterAll
    static void stop() {
        bedrock.close();
    }

    @Autowired
    ChatModel chatModel;

    @Autowired
    EmbeddingModel embeddingModel;

    @Autowired
    ConversationService conversations;

    @Autowired
    CustomerPreferences preferences;

    @Autowired
    MeterRegistry meters;

    @BeforeEach
    void clean() {
        bedrock.reset();
        meters.clear();
    }

    double sum(String meter) {
        return meters.find(meter).counters().stream()
                .mapToDouble(Counter::count).sum();
    }

    @Autowired
    MockMvc mvc;

    @Test
    void theLoadBalancerCanAskWhetherATaskIsReady() throws Exception {
        // No sign-in: the load balancer has none.
        mvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk());
        mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk());
    }

    @Test
    void theAwsProfileUsesBedrockForChatAndEmbeddings() {
        assertThat(chatModel).isInstanceOf(BedrockProxyChatModel.class);
        assertThat(embeddingModel)
                .isInstanceOf(BedrockTitanEmbeddingModel.class);
    }

    @Test
    void aTurnGoesToTheGlobalProfileWithCachePoints() {
        bedrock.text("Hello.", 50, 2000, 0, 5);
        conversations.send(1L, ConversationIds.newConversation(), "Hi");

        assertThat(bedrock.paths).containsExactly(
                "/model/global.anthropic.claude-sonnet-5-5/converse");
        JsonNode request = bedrock.requests.get(0);
        assertThat(request.get("system").toString()).contains("cachePoint");
        JsonNode tools = request.get("toolConfig").get("tools");
        assertThat(tools.get(tools.size() - 1).has("cachePoint")).isTrue();
    }

    @Test
    void customerNotesComeAfterTheCachePoint() {
        preferences.remember(3L, "DELIVERY_SLOT", "EVENING");
        bedrock.text("Hello.", 50, 2000, 0, 5);
        conversations.send(3L, ConversationIds.newConversation(), "Hi");

        JsonNode system = bedrock.requests.get(0).get("system");
        int cachePoint = -1;
        int notes = -1;
        for (int i = 0; i < system.size(); i++) {
            if (system.get(i).has("cachePoint")) {
                cachePoint = i;
            }
            if (system.get(i).toString().contains("EVENING")) {
                notes = i;
            }
        }
        assertThat(notes).isGreaterThan(cachePoint);
    }

    @Test
    void theCostUsesThePriceOfTheRequestedModel() {
        bedrock.text("Hello.", 50, 2000, 0, 5);
        conversations.send(1L, ConversationIds.newConversation(), "Hi");

        // Fresh 50 x $2, written 2,000 x $2.50, output 5 x $10, per
        // million tokens: Bedrock's answer names no model.
        assertThat(sum("opspilot.ai.cost.usd"))
                .isCloseTo(0.00515, within(1e-9));
        assertThat(sum("opspilot.ai.unpriced.calls")).isZero();
    }

    @Test
    void throttlingIsRetriedByTheAwsSdkThenFails() {
        bedrock.fail(429, "ThrottlingException", 10);
        long start = System.nanoTime();

        assertThatThrownBy(() -> conversations.send(1L,
                ConversationIds.newConversation(), "Hi"))
                .isInstanceOf(ThrottlingException.class);

        long millis = (System.nanoTime() - start) / 1_000_000;
        System.out.printf("Throttled: %d attempts in %d ms%n",
                bedrock.paths.size(), millis);
        // AWS SDK 2.55 (from Spring AI 2.0.3): the legacy default, four.
        assertThat(bedrock.paths).hasSize(4);
    }
}
