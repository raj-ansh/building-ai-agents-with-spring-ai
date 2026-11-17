package com.rajkumarpanda.agents.mcp;

import java.util.List;

import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import tools.jackson.databind.json.JsonMapper;

/**
 * Replaces the auto-configured stateless transport, which accepts any
 * browser Origin. Not used in STDIO mode.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "spring.ai.mcp.server.protocol",
        havingValue = "STATELESS")
class McpTransportConfig {

    @Bean
    WebMvcStatelessServerTransport webMvcStatelessServerTransport(
            @Qualifier("mcpServerJsonMapper") JsonMapper jsonMapper,
            @Value("${opspilot.mcp.allowed-origins}") List<String> origins) {
        return WebMvcStatelessServerTransport.builder()
                .jsonMapper(new JacksonMcpJsonMapper(jsonMapper))
                .messageEndpoint("/mcp")
                // Blocks DNS rebinding: a web page cannot call this server.
                .securityValidator(DefaultServerTransportSecurityValidator
                        .builder().allowedOrigins(origins).build())
                .build();
    }
}
