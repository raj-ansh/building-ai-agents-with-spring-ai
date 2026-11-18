package com.rajkumarpanda.agents.desk;

import org.springaicommunity.mcp.security.client.sync.oauth2.http.client.OAuth2ClientCredentialsSyncHttpRequestCustomizer;
import org.springframework.ai.mcp.customizer.McpClientCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.InMemoryOAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProviderBuilder;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;

/**
 * The "oauth" profile: the desk gets an access token with the client
 * credentials grant and sends it to kartly-orders as a bearer token.
 */
@Configuration(proxyBeanMethods = false)
@Profile("oauth")
class OAuthClientConfig {

    @Bean
    AuthorizedClientServiceOAuth2AuthorizedClientManager tokens(
            ClientRegistrationRepository registrations,
            @Value("${opspilot.desk.kartly-resource}") String resource) {
        // RFC 8707: name the server the token is for. The server
        // rejects tokens whose "aud" is not its own URL.
        var tokenClient = new RestClientClientCredentialsTokenResponseClient();
        tokenClient.addParametersConverter(grant -> {
            MultiValueMap<String, String> extra = new LinkedMultiValueMap<>();
            extra.add("resource", resource);
            return extra;
        });
        var manager = new AuthorizedClientServiceOAuth2AuthorizedClientManager(
                registrations,
                new InMemoryOAuth2AuthorizedClientService(registrations));
        manager.setAuthorizedClientProvider(
                OAuth2AuthorizedClientProviderBuilder.builder()
                        .clientCredentials(c -> c
                                .accessTokenResponseClient(tokenClient))
                        .build());
        return manager;
    }

    /** Adds "Authorization: Bearer ..." on the kartly-orders connection. */
    @Bean
    McpClientCustomizer<HttpClientStreamableHttpTransport.Builder>
            kartlyBearerToken(
                    AuthorizedClientServiceOAuth2AuthorizedClientManager tokens) {
        return (connectionName, transport) -> {
            if ("kartly-orders".equals(connectionName)) {
                transport.addHttpRequestCustomizer(
                        new OAuth2ClientCredentialsSyncHttpRequestCustomizer(
                                tokens, "kartly-orders"));
            }
        };
    }
}
