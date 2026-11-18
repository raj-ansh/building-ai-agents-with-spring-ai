package com.rajkumarpanda.agents.desk;

import org.springframework.ai.mcp.customizer.McpClientCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;

/** Credentials for each MCP connection, from environment variables. */
@Configuration(proxyBeanMethods = false)
class McpClientConfig {

    /** Sends the Kartly API key to the kartly-orders connection only. */
    @Bean
    @Profile("!oauth")
    McpClientCustomizer<HttpClientStreamableHttpTransport.Builder>
            kartlyApiKey(@Value("${KARTLY_MCP_API_KEY:}") String apiKey) {
        return (connectionName, transport) -> {
            if ("kartly-orders".equals(connectionName)
                    && !apiKey.isBlank()) {
                transport.addHttpRequestCustomizer(
                        (request, method, uri, body, context) ->
                                request.header("X-API-Key", apiKey));
            }
        };
    }
}
