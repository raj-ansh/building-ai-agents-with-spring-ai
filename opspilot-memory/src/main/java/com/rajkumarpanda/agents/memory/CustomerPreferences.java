package com.rajkumarpanda.agents.memory;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Long-term memory: small, typed facts that the customer can see. */
@Service
public class CustomerPreferences {

    private final JdbcClient jdbc;

    public CustomerPreferences(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns false, and stores nothing, if the pair is not allowed. */
    public boolean remember(Long customerId, String key, String value) {
        boolean allowed = Arrays.stream(PreferenceKey.values())
                .anyMatch(k -> k.name().equals(key) && k.allows(value));
        if (!allowed) {
            return false;
        }
        jdbc.sql("""
                INSERT INTO customer_preference
                    (customer_id, pref_key, pref_value)
                VALUES (:customer, :key, :value)
                ON CONFLICT (customer_id, pref_key)
                DO UPDATE SET pref_value = :value, updated_at = now()
                """)
                .param("customer", customerId)
                .param("key", key)
                .param("value", value)
                .update();
        return true;
    }

    public Map<PreferenceKey, String> of(Long customerId) {
        Map<PreferenceKey, String> preferences = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT pref_key, pref_value FROM customer_preference
                WHERE customer_id = :customer ORDER BY pref_key
                """)
                .param("customer", customerId)
                .query(rs -> {
                    preferences.put(
                            PreferenceKey.valueOf(rs.getString("pref_key")),
                            rs.getString("pref_value"));
                });
        return preferences;
    }

    /** Text for the system prompt, or nothing if there is nothing. */
    public String asPromptText(Long customerId) {
        Map<PreferenceKey, String> preferences = of(customerId);
        if (preferences.isEmpty()) {
            return "";
        }
        return preferences.entrySet().stream()
                .map(e -> "- " + e.getKey().label() + ": " + e.getValue())
                .collect(Collectors.joining("\n",
                        "\n\nThis customer's saved preferences:\n", ""));
    }
}
