package com.rajkumarpanda.agents.chat.team;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.a2aproject.sdk.A2A;
import org.a2aproject.sdk.client.Client;
import org.a2aproject.sdk.client.TaskEvent;
import org.a2aproject.sdk.client.config.ClientConfig;
import org.a2aproject.sdk.client.transport.jsonrpc.JSONRPCTransport;
import org.a2aproject.sdk.client.transport.jsonrpc.JSONRPCTransportConfig;
import org.a2aproject.sdk.client.transport.spi.interceptors.ClientCallContext;
import org.a2aproject.sdk.spec.AgentCard;
import org.a2aproject.sdk.spec.CancelTaskParams;
import org.a2aproject.sdk.spec.Task;
import org.a2aproject.sdk.spec.TaskQueryParams;
import org.a2aproject.sdk.spec.TaskState;
import org.a2aproject.sdk.spec.TextPart;
import org.springframework.stereotype.Component;

/**
 * Calls the warehouse team's stock agent over A2A. That agent runs in
 * another service, owned by another team: OpsPilot sees only its Agent
 * Card and its answers, not its prompts, tools or model.
 */
@Component
public class StockAgentClient {

    private final TeamProperties props;
    private final AtomicReference<AgentCard> card = new AtomicReference<>();

    public StockAgentClient(TeamProperties props) {
        this.props = props;
    }

    /** Sends one question and waits for the finished task's text. */
    public String ask(String question) {
        long deadline = System.nanoTime()
                + props.stockAgentTimeout().toNanos();
        CompletableFuture<Task> sent = new CompletableFuture<>();
        ClientCallContext auth = new ClientCallContext(Map.of(),
                Map.of("X-API-Key", props.stockAgentKey()));
        try (Client client = Client.builder(card())
                .clientConfig(ClientConfig.builder()
                        .setStreaming(false).build())
                .withTransport(JSONRPCTransport.class,
                        new JSONRPCTransportConfig())
                .addConsumer((event, agentCard) -> {
                    if (event instanceof TaskEvent taskEvent) {
                        sent.complete(taskEvent.getTask());
                    }
                })
                .build()) {
            client.sendMessage(A2A.toUserMessage(question), auth);
            Task task = sent.get(props.stockAgentTimeout().toMillis(),
                    TimeUnit.MILLISECONDS);
            // A task can outlive the request: poll until it is final.
            while (!task.status().state().isFinal()) {
                if (System.nanoTime() > deadline) {
                    client.cancelTask(new CancelTaskParams(task.id()), auth);
                    throw new IllegalStateException("no answer in time");
                }
                Thread.sleep(1_000);
                task = client.getTask(new TaskQueryParams(task.id()), auth);
            }
            if (task.status().state() != TaskState.TASK_STATE_COMPLETED) {
                throw new IllegalStateException("the stock agent ended in "
                        + task.status().state());
            }
            return task.artifacts().stream()
                    .flatMap(artifact -> artifact.parts().stream())
                    .filter(TextPart.class::isInstance)
                    .map(part -> ((TextPart) part).text())
                    .reduce("", String::concat);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "The stock agent is not available: " + e.getMessage(), e);
        }
    }

    /** The Agent Card, fetched once: it says where and how to call. */
    private AgentCard card() throws Exception {
        AgentCard known = card.get();
        if (known == null) {
            known = A2A.getAgentCard(props.stockAgentUrl());
            card.set(known);
        }
        return known;
    }
}
