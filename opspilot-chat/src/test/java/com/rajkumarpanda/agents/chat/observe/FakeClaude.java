package com.rajkumarpanda.agents.chat.observe;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Claude's Messages API on localhost: it keeps every request and plays
 * back scripted replies. It shows what Spring AI sends and how it reads
 * usage numbers. It caches nothing and says nothing about real Claude.
 */
public class FakeClaude implements AutoCloseable {

    public final List<JsonNode> requests = new CopyOnWriteArrayList<>();
    private final Queue<String> replies = new ConcurrentLinkedQueue<>();
    private final Queue<Failure> failures = new ConcurrentLinkedQueue<>();

    /** An HTTP error, with headers given as name, value, name, value. */
    private record Failure(int status, String... headers) {
    }

    private final HttpServer server;

    public FakeClaude() {
        try {
            server = HttpServer.create(new InetSocketAddress(
                    InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/v1/messages", exchange -> {
            requests.add(JsonMapper.shared().readTree(
                    exchange.getRequestBody().readAllBytes()));
            Failure failure = failures.poll();
            if (failure != null) {
                for (int i = 0; i < failure.headers().length; i += 2) {
                    exchange.getResponseHeaders().add(failure.headers()[i],
                            failure.headers()[i + 1]);
                }
                byte[] error = """
                        {"type": "error", "error": {"type": "api_error",
                         "message": "Scripted failure"}}"""
                        .getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(failure.status(), error.length);
                exchange.getResponseBody().write(error);
                exchange.close();
                return;
            }
            String next = replies.poll();
            byte[] body = (next == null ? "{}" : next)
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders()
                    .add("Content-Type", "application/json");
            exchange.sendResponseHeaders(next == null ? 500 : 200,
                    body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    public void reset() {
        requests.clear();
        replies.clear();
        failures.clear();
    }

    public void text(String text, int input, int write, int read,
            int output) {
        reply("""
                {"type": "text", "text": "%s"}""".formatted(text),
                "end_turn", input, write, read, output);
    }

    public void toolUse(String tool, String json, int input, int write,
            int read, int output) {
        reply("""
                {"type": "tool_use", "id": "toolu_1", "name": "%s",
                 "input": %s}""".formatted(tool, json),
                "tool_use", input, write, read, output);
    }

    private void reply(String content, String stopReason, int input,
            int write, int read, int output) {
        replies.add("""
                {"id": "msg_1", "type": "message", "role": "assistant",
                 "model": "claude-sonnet-5-5", "content": [%s],
                 "stop_reason": "%s", "stop_sequence": null,
                 "usage": {"input_tokens": %d, "output_tokens": %d,
                   "cache_creation_input_tokens": %d,
                   "cache_read_input_tokens": %d}}
                """.formatted(content, stopReason, input, output, write,
                read));
    }

    /** The next calls fail with this status, before any reply. */
    public void fail(int status, int times, String... headers) {
        for (int i = 0; i < times; i++) {
            failures.add(new Failure(status, headers));
        }
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
