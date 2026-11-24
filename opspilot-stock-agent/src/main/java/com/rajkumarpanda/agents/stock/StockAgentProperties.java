package com.rajkumarpanda.agents.stock;

import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the stock agent: where callers reach it, and one API key
 * per calling agent (from environment variables, never from the code).
 */
@ConfigurationProperties("opspilot.stock")
public record StockAgentProperties(String url,
        Map<String, String> callerKeys) {

    public StockAgentProperties {
        callerKeys = callerKeys == null ? Map.of() : callerKeys;
    }
}
