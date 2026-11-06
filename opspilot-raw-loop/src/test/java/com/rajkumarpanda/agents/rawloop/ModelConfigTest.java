package com.rajkumarpanda.agents.rawloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

class ModelConfigTest {

    @Test
    void defaultsToLocalOllama() {
        ModelConfig config = ModelConfig.fromEnv(Map.of());
        assertThat(config.baseUrl()).isEqualTo("http://localhost:11434");
        assertThat(config.model()).isEqualTo("llama3.2:3b");
        assertThat(config.timeout()).hasSeconds(300);
    }

    @Test
    void anthropicNeedsAnApiKey() {
        assertThatThrownBy(() -> ModelConfig.fromEnv(
                Map.of("OPSPILOT_PROVIDER", "anthropic")))
                .hasMessageContaining("ANTHROPIC_API_KEY");
    }

    @Test
    void anthropicUsesSonnetByDefault() {
        ModelConfig config = ModelConfig.fromEnv(Map.of(
                "OPSPILOT_PROVIDER", "anthropic",
                "ANTHROPIC_API_KEY", "sk-test"));
        assertThat(config.baseUrl()).isEqualTo("https://api.anthropic.com");
        assertThat(config.model()).isEqualTo("claude-sonnet-5-5");
    }
}
