package com.rajkumarpanda.agents.chat.reliable;

import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;

import com.anthropic.errors.BadRequestException;

import io.micrometer.core.instrument.MeterRegistry;
import reactor.core.publisher.Flux;

/**
 * Sends each model call to the primary model and, if that fails, to the
 * fallback. A request that is itself wrong is not sent twice.
 */
public class FallbackChatModel implements ChatModel {

    private static final Logger log =
            LoggerFactory.getLogger(FallbackChatModel.class);

    private final ChatModel primary;
    private final ChatModel fallback;
    private final MeterRegistry meters;

    public FallbackChatModel(ChatModel primary, ChatModel fallback,
            MeterRegistry meters) {
        this.primary = primary;
        this.fallback = fallback;
        this.meters = meters;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        try {
            return primary.call(prompt);
        } catch (RuntimeException e) {
            if (!worthFallingBack(e)) {
                throw e;
            }
            recordFallback(e);
            return fallback.call(forFallback(prompt));
        }
    }

    /** Falls back only before the first chunk: no half answers twice. */
    @Override
    public Flux<ChatResponse> stream(Prompt prompt) {
        return Flux.defer(() -> {
            AtomicBoolean started = new AtomicBoolean();
            return primary.stream(prompt)
                    .doOnNext(chunk -> started.set(true))
                    .onErrorResume(e -> !started.get() && worthFallingBack(e),
                            e -> {
                                recordFallback(e);
                                return fallback.stream(forFallback(prompt));
                            });
        });
    }

    static boolean worthFallingBack(Throwable e) {
        return !(e instanceof BadRequestException
                || e instanceof IllegalArgumentException);
    }

    /**
     * The fallback's own options (its model name, for a start), plus what
     * the request needs: its tools, tool context and output limit.
     */
    Prompt forFallback(Prompt prompt) {
        ChatOptions.Builder<?> options = fallback.getOptions().mutate();
        ChatOptions requested = prompt.getOptions();
        if (requested != null && requested.getMaxTokens() != null) {
            options.maxTokens(requested.getMaxTokens());
        }
        if (options instanceof ToolCallingChatOptions.Builder<?> tools
                && requested instanceof ToolCallingChatOptions asked) {
            tools.toolCallbacks(asked.getToolCallbacks())
                    .toolContext(asked.getToolContext());
        }
        return prompt.mutate().chatOptions(options.build()).build();
    }

    private void recordFallback(Throwable e) {
        log.warn("Primary model failed, using the fallback: {}",
                e.toString());
        meters.counter("opspilot.ai.fallbacks", "error",
                e.getClass().getSimpleName()).increment();
    }

    /** ChatClient builds its options from these: the primary's type. */
    @Override
    public ChatOptions getOptions() {
        return primary.getOptions();
    }
}
