package com.rajkumarpanda.agents.rawloop;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A stand-in for the Messages API: replays canned JSON replies and
 * records every request, so tests run with no network and no cost.
 */
class FakeMessagesServer implements AutoCloseable {

    record Received(Map<String, List<String>> headers, JsonNode body) {
    }

    private final HttpServer server;
    private final Deque<String> replies = new ArrayDeque<>();
    private final List<Received> requests = new ArrayList<>();
    private final JsonMapper json = JsonMapper.builder().build();
    private String repeatReply;

    FakeMessagesServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/messages", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8);
            requests.add(new Received(
                    exchange.getRequestHeaders(), json.readTree(body)));
            String reply = replies.isEmpty() ? repeatReply : replies.poll();
            byte[] bytes = reply.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add(
                    "content-type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    FakeMessagesServer reply(String responseJson) {
        replies.add(responseJson);
        return this;
    }

    /** Reply with this JSON forever, once the queued replies run out. */
    FakeMessagesServer alwaysReply(String responseJson) {
        repeatReply = responseJson;
        return this;
    }

    List<Received> requests() {
        return requests;
    }

    ModelConfig config() {
        return new ModelConfig("test",
                "http://127.0.0.1:" + server.getAddress().getPort(),
                "test-key", "test-model", 1024, Duration.ofSeconds(10));
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
