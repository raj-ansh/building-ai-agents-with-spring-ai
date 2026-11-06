package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.ollama.api.OllamaChatOptions;

/** Options are immutable: mutate() gives you a builder for a new copy. */
class ChatOptionsTest {

    @Test
    void mutateLeavesTheOriginalUnchanged() {
        ChatOptions defaults = ChatOptions.builder()
                .model("llama3.2:3b")
                .maxTokens(1024)
                .build();

        ChatOptions brief = defaults.mutate()
                .maxTokens(150)
                .build();

        assertThat(defaults.getMaxTokens()).isEqualTo(1024);
        assertThat(brief.getMaxTokens()).isEqualTo(150);
        assertThat(brief.getModel()).isEqualTo("llama3.2:3b");
    }

    @Test
    void providerOptionsAddProviderSettings() {
        OllamaChatOptions ollama = OllamaChatOptions.builder()
                .model("llama3.2:3b")
                .numCtx(8192)
                .build();

        OllamaChatOptions bigger = ollama.mutate().numCtx(16384).build();

        assertThat(ollama.getNumCtx()).isEqualTo(8192);
        assertThat(bigger.getNumCtx()).isEqualTo(16384);
        assertThat(bigger.getModel()).isEqualTo("llama3.2:3b");
    }
}
