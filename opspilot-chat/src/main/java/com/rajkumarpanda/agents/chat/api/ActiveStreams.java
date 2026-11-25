package com.rajkumarpanda.agents.chat.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

/**
 * One streamed reply per customer at a time, and a way to stop it. A
 * second tab, a double click or a script cannot start ten model calls
 * for one person, and Stop really stops the model.
 */
@Component
class ActiveStreams {

    private final Map<Long, Sinks.Empty<Void>> running =
            new ConcurrentHashMap<>();

    /** A stop signal for a new reply, or null if one is running. */
    Mono<Void> tryStart(Long customerId) {
        Sinks.Empty<Void> stop = Sinks.empty();
        return running.putIfAbsent(customerId, stop) == null
                ? stop.asMono() : null;
    }

    /** Stops this customer's reply; false if none is running. */
    boolean stop(Long customerId) {
        Sinks.Empty<Void> stop = running.get(customerId);
        return stop != null && stop.tryEmitEmpty().isSuccess();
    }

    void finish(Long customerId) {
        running.remove(customerId);
    }
}
