package com.rajkumarpanda.agents.chat.reliable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpServer;

/**
 * Ollama's chat endpoint on localhost, playing a script of answers:
 * an HTTP status, and how long to wait before sending it.
 */
class FakeOllama implements AutoCloseable {

    record Step(int status, long delayMillis) {
    }

    static final String ANSWER = """
            {"model": "llama3.2:3b", "created_at": "2026-11-30T10:00:00Z",
             "message": {"role": "assistant", "content": "Hi."},
             "done": true, "done_reason": "stop",
             "prompt_eval_count": 10, "eval_count": 2}""";

    final AtomicInteger requests = new AtomicInteger();
    private final Queue<Step> script = new ConcurrentLinkedQueue<>();
    private final HttpServer server;

    FakeOllama() {
        try {
            server = HttpServer.create(new InetSocketAddress(
                    InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/api/chat", exchange -> {
            requests.incrementAndGet();
            exchange.getRequestBody().readAllBytes();
            Step step = script.poll();
            if (step == null) {
                step = new Step(200, 0);
            }
            try {
                Thread.sleep(step.delayMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] body = (step.status() == 200 ? ANSWER
                    : "{\"error\": \"scripted failure\"}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders()
                    .add("Content-Type", "application/json");
            try {
                exchange.sendResponseHeaders(step.status(), body.length);
                exchange.getResponseBody().write(body);
            } catch (IOException e) {
                // The client gave up waiting; nothing to send to.
            }
            exchange.close();
        });
        server.start();
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    void script(Step... steps) {
        script.clear();
        requests.set(0);
        script.addAll(List.of(steps));
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
