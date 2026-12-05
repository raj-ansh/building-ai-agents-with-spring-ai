package com.rajkumarpanda.agents.chat.aws;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Bedrock's Converse API on localhost: it keeps every request and plays
 * back scripted replies. It shows what Spring AI and the AWS SDK send.
 * It says nothing about how real Bedrock answers or caches.
 */
public class FakeBedrock implements AutoCloseable {

    public final List<String> paths = new CopyOnWriteArrayList<>();
    public final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    private final Queue<String> replies = new ConcurrentLinkedQueue<>();
    private final Queue<Failure> failures = new ConcurrentLinkedQueue<>();

    /** An AWS error: HTTP status and the error's type name. */
    private record Failure(int status, String type) {
    }

    private final HttpServer server;

    public FakeBedrock() {
        try {
            server = HttpServer.create(new InetSocketAddress(
                    InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/model/", this::handle);
        server.start();
    }

    private void handle(HttpExchange exchange) throws IOException {
        paths.add(exchange.getRequestURI().getRawPath());
        requests.add(JsonMapper.shared().readTree(
                exchange.getRequestBody().readAllBytes()));
        Failure failure = failures.poll();
        String next = failure == null ? replies.poll() : null;
        int status = failure != null ? failure.status()
                : next == null ? 500 : 200;
        String body = failure != null
                ? """
                  {"__type": "%s", "message": "Scripted failure"}"""
                        .formatted(failure.type())
                : next == null ? "{}" : next;
        if (failure != null) {
            exchange.getResponseHeaders()
                    .add("x-amzn-ErrorType", failure.type());
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders()
                .add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void reset() {
        paths.clear();
        requests.clear();
        replies.clear();
        failures.clear();
    }

    public void text(String text, int input, int write, int read,
            int output) {
        reply("""
                {"text": "%s"}""".formatted(text), "end_turn",
                input, write, read, output);
    }

    public void toolUse(String tool, String json, int input, int write,
            int read, int output) {
        reply("""
                {"toolUse": {"toolUseId": "tooluse_1", "name": "%s",
                 "input": %s}}""".formatted(tool, json), "tool_use",
                input, write, read, output);
    }

    private void reply(String content, String stopReason, int input,
            int write, int read, int output) {
        replies.add("""
                {"output": {"message": {"role": "assistant",
                  "content": [%s]}},
                 "stopReason": "%s",
                 "usage": {"inputTokens": %d, "outputTokens": %d,
                   "totalTokens": %d, "cacheWriteInputTokens": %d,
                   "cacheReadInputTokens": %d},
                 "metrics": {"latencyMs": 1}}
                """.formatted(content, stopReason, input, output,
                input + write + read + output, write, read));
    }

    /** The next calls fail, before any reply. */
    public void fail(int status, String type, int times) {
        for (int i = 0; i < times; i++) {
            failures.add(new Failure(status, type));
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
