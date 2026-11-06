package com.rajkumarpanda.agents.rawloop;

import java.time.Duration;
import java.util.Map;

/**
 * Where to send Messages API requests, and with which model.
 * One record covers both Claude and a local Ollama server, because
 * Ollama accepts the same request and response format.
 */
public record ModelConfig(
        String provider,
        String baseUrl,
        String apiKey,
        String model,
        int maxTokens,
        Duration timeout) {

    public static ModelConfig fromEnv() {
        return fromEnv(System.getenv());
    }

    static ModelConfig fromEnv(Map<String, String> env) {
        String provider = env.getOrDefault("OPSPILOT_PROVIDER", "ollama");
        int maxTokens = Integer.parseInt(
                env.getOrDefault("OPSPILOT_MAX_TOKENS", "16000"));
        Duration timeout = Duration.ofSeconds(Long.parseLong(
                env.getOrDefault("OPSPILOT_TIMEOUT_SECONDS", "300")));
        return switch (provider) {
            case "anthropic" -> new ModelConfig(
                    provider,
                    "https://api.anthropic.com",
                    required(env, "ANTHROPIC_API_KEY"),
                    env.getOrDefault("ANTHROPIC_MODEL", "claude-sonnet-5-5"),
                    maxTokens, timeout);
            case "ollama" -> new ModelConfig(
                    provider,
                    env.getOrDefault("OLLAMA_BASE_URL",
                            "http://localhost:11434"),
                    "ollama", // a local Ollama server ignores the key
                    env.getOrDefault("OLLAMA_MODEL", "llama3.2:3b"),
                    maxTokens, timeout);
            default -> throw new IllegalArgumentException(
                    "OPSPILOT_PROVIDER must be anthropic or ollama, not "
                            + provider);
        };
    }

    private static String required(Map<String, String> env, String name) {
        String value = env.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " is not set");
        }
        return value;
    }
}
