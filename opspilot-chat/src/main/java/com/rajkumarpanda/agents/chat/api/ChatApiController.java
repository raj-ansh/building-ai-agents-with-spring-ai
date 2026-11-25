package com.rajkumarpanda.agents.chat.api;

import java.util.List;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rajkumarpanda.agents.memory.ConversationIds;

import reactor.core.publisher.Flux;

/**
 * The chat API for the browser: start a conversation, read its history,
 * and stream a reply. DEMO ONLY: the customer comes from a header;
 * Chapter 19 replaces it with a login.
 */
@RestController
@RequestMapping("/api/chat")
@EnableConfigurationProperties(ChatApiProperties.class)
class ChatApiController {

    record NewConversation(String conversationId) {
    }

    record MessageRequest(String message) {
    }

    /** One line of a conversation, as the browser shows it. */
    record Line(String role, String text) {
    }

    private final ChatStreamService streams;
    private final ChatMemory memory;

    ChatApiController(ChatStreamService streams, ChatMemory memory) {
        this.streams = streams;
        this.memory = memory;
    }

    @PostMapping("/conversations")
    NewConversation start() {
        return new NewConversation(ConversationIds.newConversation());
    }

    /** The stored history: what the customer and the assistant said. */
    @GetMapping("/conversations/{id}/messages")
    List<Line> history(@RequestHeader("X-Customer-Id") Long customerId,
            @PathVariable String id) {
        return memory.get(ConversationIds.memoryId(customerId, id)).stream()
                .filter(m -> m.getMessageType() == MessageType.USER
                        || m.getMessageType() == MessageType.ASSISTANT)
                .filter(m -> m.getText() != null && !m.getText().isBlank())
                .map(m -> new Line(m.getMessageType() == MessageType.USER
                        ? "customer" : "assistant", m.getText()))
                .toList();
    }

    /** The reply as Server-Sent Events: tool, token..., then done. */
    @PostMapping(path = "/conversations/{id}/stream",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    Flux<ServerSentEvent<ChatEvent>> stream(
            @RequestHeader("X-Customer-Id") Long customerId,
            @PathVariable String id, @RequestBody MessageRequest request) {
        ConversationIds.memoryId(customerId, id);       // rejects bad IDs
        return streams.stream(customerId, id, request.message())
                // JSON data keeps leading spaces, which plain SSE text
                // loses: a client strips one space after "data:".
                .map(event -> ServerSentEvent.builder(event)
                        .event(event.type())
                        .build());
    }

    /**
     * Stop: a closed browser tab is noticed only at the next write, so
     * the client says so explicitly, and the model call is cancelled.
     */
    @DeleteMapping("/conversations/{id}/stream")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void stop(@RequestHeader("X-Customer-Id") Long customerId,
            @PathVariable String id) {
        streams.stop(customerId);
    }
}
