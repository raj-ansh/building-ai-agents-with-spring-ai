package com.rajkumarpanda.agents.mcp;

import java.time.Duration;
import java.util.List;

import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import tools.jackson.databind.json.JsonMapper;

/**
 * Replaces the auto-configured HTTP transports, which accept any
 * browser Origin. Not used in STDIO mode.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
class McpTransportConfig {

    @Bean
    @ConditionalOnProperty(name = "spring.ai.mcp.server.protocol",
            havingValue = "STATELESS")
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

    /** The stateful transport (Chapter 12), with limits on sessions. */
    @Bean
    @ConditionalOnProperty(name = "spring.ai.mcp.server.protocol",
            havingValue = "STREAMABLE")
    WebMvcStreamableServerTransportProvider webMvcStreamableTransport(
            @Qualifier("mcpServerJsonMapper") JsonMapper jsonMapper,
            @Value("${opspilot.mcp.allowed-origins}") List<String> origins,
            @Value("${opspilot.mcp.sessions.max}") long maxSessions,
            @Value("${opspilot.mcp.sessions.idle-timeout}")
            Duration idleTimeout) {
        return WebMvcStreamableServerTransportProvider.builder()
                .jsonMapper(new JacksonMcpJsonMapper(jsonMapper))
                .mcpEndpoint("/mcp")
                .securityValidator(DefaultServerTransportSecurityValidator
                        .builder().allowedOrigins(origins).build())
                // Past the limit, initialize gets HTTP 503.
                .maxSessions(maxSessions)
                // Ends sessions whose client went away without saying so.
                .sessionIdleTimeout(idleTimeout)
                .build();
    }
}
