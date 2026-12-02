package com.rajkumarpanda.agents.chat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/**
 * 40 customers ask at once; the model takes 2 s per answer. How long do
 * they wait with 10 platform threads, with virtual threads, and with
 * virtual threads and a limit of 8 turns? Run: -Dexperiment=true.
 */
@EnabledIfSystemProperty(named = "experiment", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = { "spring.ai.model.chat=none",
                "spring.ai.model.embedding=none",
                "opspilot.security.demo.password=test-only",
                "server.tomcat.threads.max=10",
                "opspilot.reliability.max-concurrent-turns=1000",
                "management.otlp.metrics.export.enabled=false",
                "management.tracing.export.enabled=false" })
@Import({ PostgresTestContainer.class, VirtualThreadsExperiment.Slow.class })
class VirtualThreadsExperiment {

    static final int CUSTOMERS = 40;

    /** Answers after 2 seconds and counts the calls running at once. */
    static class SlowChatModel implements ChatModel {

        final AtomicInteger running = new AtomicInteger();
        final AtomicInteger peak = new AtomicInteger();

        @Override
        public ChatResponse call(Prompt prompt) {
            peak.accumulateAndGet(running.incrementAndGet(), Math::max);
            try {
                Thread.sleep(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                running.decrementAndGet();
            }
            return new ChatResponse(
                    List.of(new Generation(new AssistantMessage("Done."))),
                    ChatResponseMetadata.builder()
                            .usage(new DefaultUsage(10, 2)).build());
        }

        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder().build();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Slow {
        @Bean
        SlowChatModel chatModel() {
            return new SlowChatModel();
        }

        @Bean
        WordHashEmbeddingModel embeddingModel() {
            return new WordHashEmbeddingModel();
        }
    }

    @LocalServerPort
    int port;

    @Autowired
    SlowChatModel model;

    void run(String name) throws Exception {
        String auth = "Basic " + Base64.getEncoder().encodeToString(
                "asha.rao@example.com:test-only"
                        .getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/agent"))
                .header("Authorization", auth)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"message\": \"Hi\"}"))
                .timeout(Duration.ofSeconds(120))
                .build();
        try (HttpClient client = HttpClient.newBuilder()
                .executor(Executors.newVirtualThreadPerTaskExecutor())
                .build()) {
            // One request first, so start-up costs are not measured.
            client.send(request, HttpResponse.BodyHandlers.ofString());
            model.peak.set(0);
            long start = System.nanoTime();
            List<CompletableFuture<Long>> waits = IntStream.range(0, CUSTOMERS)
                    .mapToObj(i -> client.sendAsync(request,
                                    HttpResponse.BodyHandlers.ofString())
                            .thenApply(r -> r.statusCode() * 1_000_000L
                                    + (System.nanoTime() - start) / 1_000_000))
                    .toList();
            Map<Integer, Integer> statuses = new TreeMap<>();
            long slowest = 0;
            for (CompletableFuture<Long> wait : waits) {
                long result = wait.get();
                statuses.merge((int) (result / 1_000_000), 1, Integer::sum);
                slowest = Math.max(slowest, result % 1_000_000);
            }
            System.out.printf("SUMMARY %-24s statuses=%s slowest=%.1f s "
                    + "peak model calls=%d%n", name, statuses,
                    slowest / 1000.0, model.peak.get());
        }
    }

    @Nested
    @TestPropertySource(properties = "spring.threads.virtual.enabled=false")
    class PlatformThreads {
        @Test
        void fortyCustomers() throws Exception {
            run("10 platform threads");
        }
    }

    @Nested
    @TestPropertySource(properties = "spring.threads.virtual.enabled=true")
    class VirtualThreads {
        @Test
        void fortyCustomers() throws Exception {
            run("virtual threads");
        }
    }

    @Nested
    @TestPropertySource(properties = { "spring.threads.virtual.enabled=true",
            "opspilot.reliability.max-concurrent-turns=8" })
    class VirtualThreadsAndALimit {
        @Test
        void fortyCustomers() throws Exception {
            run("virtual threads, limit 8");
        }
    }
}
