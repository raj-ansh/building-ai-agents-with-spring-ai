package com.rajkumarpanda.agents.chat.api;

import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.chat.ConversationService;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

/**
 * The conversation agent of Chapter 8 as a stream of events: tool calls
 * as they happen, the answer piece by piece, then done or error.
 */
@Service
public class ChatStreamService {

    private static final Logger log =
            LoggerFactory.getLogger(ChatStreamService.class);

    private final ConversationService conversations;
    private final ActiveStreams active;
    private final ChatApiProperties props;

    public ChatStreamService(ConversationService conversations,
            ActiveStreams active, ChatApiProperties props) {
        this.conversations = conversations;
        this.active = active;
        this.props = props;
    }

    public Flux<ChatEvent> stream(Long customerId, String conversationId,
            String message) {
        check(message);
        Mono<Void> stop = active.tryStart(customerId);
        if (stop == null) {
            throw new ChatApiErrors.Busy();
        }
        AtomicBoolean stopped = new AtomicBoolean();
        // Tool calls happen inside Spring AI's loop; a sink carries them
        // out to the client next to the answer's tokens.
        Sinks.Many<ChatEvent> tools = Sinks.many().unicast()
                .onBackpressureBuffer();
        Flux<ChatEvent> answer = conversations.stream(customerId,
                        conversationId, message,
                        name -> tools.tryEmitNext(ChatEvent.tool(name)))
                .map(ChatStreamService::text)
                .filter(text -> !text.isEmpty())
                .map(ChatEvent::token)
                .doFinally(signal -> tools.tryEmitComplete());
        return Flux.merge(tools.asFlux(), answer)
                // Stop ends the reply and cancels the model call upstream.
                .takeUntilOther(stop.then(Mono.fromCallable(
                        () -> stopped.getAndSet(true))))
                .concatWith(Flux.defer(() -> Flux.just(ChatEvent.done(
                        stopped.get() ? "stopped" : "stop"))))
                .timeout(props.streamTimeout())
                .onErrorResume(e -> Flux.just(ChatEvent.error(
                        safeMessage(e))))
                // Runs on completion, error and cancellation. A browser
                // that leaves is noticed only at the next write.
                .doFinally(signal -> {
                    active.finish(customerId);
                    log.info("stream for customer {} ended: {}", customerId,
                            signal);
                });
    }

    /** Stops the customer's running reply, if there is one. */
    public boolean stop(Long customerId) {
        return active.stop(customerId);
    }

    private void check(String message) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("The message is empty.");
        }
        if (message.length() > props.maxMessageLength()) {
            throw new IllegalArgumentException("The message is longer than "
                    + props.maxMessageLength() + " characters.");
        }
    }

    private static String text(ChatResponse response) {
        if (response.getResult() == null
                || response.getResult().getOutput().getText() == null) {
            return "";
        }
        return response.getResult().getOutput().getText();
    }

    /** What the customer sees; details go to the log, not the browser. */
    private static String safeMessage(Throwable e) {
        log.warn("stream failed", e);
        return e instanceof TimeoutException
                ? "This is taking too long. Please try again."
                : "Sorry, something went wrong. Please try again.";
    }
}
