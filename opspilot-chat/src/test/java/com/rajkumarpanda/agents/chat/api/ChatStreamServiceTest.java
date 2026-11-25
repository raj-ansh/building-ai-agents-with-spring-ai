package com.rajkumarpanda.agents.chat.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import com.rajkumarpanda.agents.chat.ConversationService;

import reactor.core.publisher.Flux;

/** The event stream around the agent, with a stub agent. */
class ChatStreamServiceTest {

    static final String ID = "1b4e28ba-2fa1-11d2-883f-0016d3cca427";

    ConversationService conversations = mock(ConversationService.class);
    ActiveStreams active = new ActiveStreams();
    ChatStreamService service = new ChatStreamService(conversations, active,
            new ChatApiProperties(2000, Duration.ofSeconds(2)));

    static ChatResponse chunk(String text) {
        return new ChatResponse(List.of(new Generation(
                new AssistantMessage(text))));
    }

    /** The stub agent calls one tool, then streams its answer. */
    @SuppressWarnings("unchecked")
    @BeforeEach
    void agentCallsAToolThenAnswers() {
        when(conversations.stream(anyLong(), anyString(), anyString(),
                any(Consumer.class))).thenAnswer(call -> {
                    Consumer<String> onTool = call.getArgument(3);
                    return Flux.defer(() -> {
                        onTool.accept("findOrder");
                        return Flux.just(chunk("Your lamp"),
                                chunk(" has arrived."));
                    });
                });
    }

    @Test
    void toolThenTokensThenDone() {
        List<ChatEvent> events = service.stream(1L, ID, "Has it arrived?")
                .collectList().block();

        assertThat(events).extracting(ChatEvent::type)
                .containsExactly("tool", "token", "token", "done");
        assertThat(events.get(0).text()).isEqualTo("findOrder");
        assertThat(events.get(2).text()).isEqualTo(" has arrived.");
    }

    @Test
    void oneReplyPerCustomerAtATime() {
        Flux<ChatEvent> first = service.stream(1L, ID, "Has it arrived?");

        assertThatThrownBy(() -> service.stream(1L, ID, "Hello?"))
                .isInstanceOf(ChatApiErrors.Busy.class);
        first.blockLast();
        assertThat(service.stream(1L, ID, "Hello?").blockLast())
                .isEqualTo(ChatEvent.done("stop"));
    }

    @Test
    void aStoppedStreamFreesTheCustomer() {
        service.stream(1L, ID, "Has it arrived?").take(1).blockLast();

        assertThat(active.tryStart(1L)).isNotNull();
    }

    @SuppressWarnings("unchecked")
    @Test
    void stopEndsTheReplyAndCancelsTheModelCall() {
        AtomicBoolean cancelled = new AtomicBoolean();
        when(conversations.stream(anyLong(), anyString(), anyString(),
                any(Consumer.class))).thenReturn(Flux.<ChatResponse>never()
                        .doOnCancel(() -> cancelled.set(true)));
        List<ChatEvent> events = new CopyOnWriteArrayList<>();
        service.stream(4L, ID, "Hi").subscribe(events::add);

        assertThat(service.stop(4L)).isTrue();

        assertThat(events).containsExactly(ChatEvent.done("stopped"));
        assertThat(cancelled).isTrue();
        assertThat(service.stop(4L)).isFalse();
    }

    @SuppressWarnings("unchecked")
    @Test
    void aFailureBecomesAnErrorEventWithoutDetails() {
        when(conversations.stream(anyLong(), anyString(), anyString(),
                any(Consumer.class))).thenReturn(Flux.error(
                        new IllegalStateException("connection refused: "
                                + "localhost:11434")));

        List<ChatEvent> events = service.stream(2L, ID, "Hi")
                .collectList().block();

        assertThat(events).extracting(ChatEvent::type)
                .containsExactly("error");
        assertThat(events.get(0).text()).doesNotContain("11434");
    }

    @SuppressWarnings("unchecked")
    @Test
    void aSlowReplyTimesOut() {
        when(conversations.stream(anyLong(), anyString(), anyString(),
                any(Consumer.class))).thenReturn(Flux.never());

        List<ChatEvent> events = service.stream(3L, ID, "Hi")
                .collectList().block();

        assertThat(events).containsExactly(ChatEvent.error(
                "This is taking too long. Please try again."));
    }

    @Test
    void emptyOrLongMessagesAreRejectedBeforeAnyModelCall() {
        assertThatThrownBy(() -> service.stream(1L, ID, " "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.stream(1L, ID, "x".repeat(2001)))
                .hasMessageContaining("2000");
        assertThat(active.tryStart(1L)).isNotNull();
    }
}
