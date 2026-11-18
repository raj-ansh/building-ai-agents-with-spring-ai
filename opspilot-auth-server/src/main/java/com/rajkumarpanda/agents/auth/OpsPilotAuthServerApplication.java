package com.rajkumarpanda.agents.auth;

import static org.springaicommunity.mcp.security.authorizationserver.config.McpAuthorizationServerConfigurer.mcpAuthorizationServer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * A development authorization server for Chapter 12. It issues tokens
 * to pre-registered clients only. Not for production.
 */
@SpringBootApplication
public class OpsPilotAuthServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpsPilotAuthServerApplication.class, args);
    }

    @Bean
    SecurityFilterChain authServer(HttpSecurity http) {
        return http
                .authorizeHttpRequests(a -> a.anyRequest().authenticated())
                // Puts the requested "resource" into the token's "aud".
                .with(mcpAuthorizationServer(), mcp ->
                        // On by default: anyone could register a client.
                        mcp.dynamicClientRegistration(false))
                .build();
    }
}
