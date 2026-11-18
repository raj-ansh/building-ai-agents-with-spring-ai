package com.rajkumarpanda.agents.mcp;

import static org.springaicommunity.mcp.security.server.config.McpApiKeyConfigurer.mcpServerApiKey;
import static org.springaicommunity.mcp.security.server.config.McpServerOAuth2Configurer.mcpServerOAuth2;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import com.rajkumarpanda.agents.mcp.StaffApiKeys.KeyConfig;

/**
 * Every HTTP request must carry an API key, or with the "oauth" profile
 * an access token. STDIO has no HTTP and is trusted like the local user.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
@EnableMethodSecurity
class McpSecurityConfig {

    @Bean
    @Profile("!oauth")
    SecurityFilterChain apiKeys(HttpSecurity http, StaffApiKeys keys) {
        return http
                .authorizeHttpRequests(a -> a.anyRequest().authenticated())
                .with(mcpServerApiKey(), apiKey ->
                        apiKey.apiKeyRepository(keys))
                .sessionManagement(s -> s.sessionCreationPolicy(
                        SessionCreationPolicy.STATELESS))
                .build();
    }

    @Bean
    @Profile("!oauth")
    StaffApiKeys staffApiKeys(Environment environment) {
        return new StaffApiKeys(Binder.get(environment)
                .bind("opspilot.mcp.api-keys", Bindable.listOf(KeyConfig.class))
                .orElse(List.of()));
    }

    @Bean
    @Profile("oauth")
    SecurityFilterChain oauth(HttpSecurity http,
            @Value("${opspilot.mcp.oauth.issuer}") String issuer) {
        // Scope "orders:read" becomes authority "orders:read", the same
        // names that the API keys use.
        JwtGrantedAuthoritiesConverter scopes =
                new JwtGrantedAuthoritiesConverter();
        scopes.setAuthorityPrefix("");
        JwtAuthenticationConverter tokens = new JwtAuthenticationConverter();
        tokens.setJwtGrantedAuthoritiesConverter(scopes);
        return http
                .authorizeHttpRequests(a -> a.anyRequest().authenticated())
                .with(mcpServerOAuth2(), oauth -> oauth
                        .authorizationServer(issuer)
                        .resourceName("Kartly orders")
                        // Off by default. The MCP spec requires it:
                        // reject tokens issued for another server.
                        .validateAudienceClaim(true)
                        .oauth2ResourceServer(rs -> rs.jwt(jwt -> jwt
                                .jwtAuthenticationConverter(tokens))))
                .sessionManagement(s -> s.sessionCreationPolicy(
                        SessionCreationPolicy.STATELESS))
                .build();
    }
}
