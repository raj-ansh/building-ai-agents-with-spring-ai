package com.rajkumarpanda.agents.mcp;

import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;

/** API keys for tests; application-test.yml registers the same ones. */
final class TestKeys {

    static final String DESK = "desk.test-desk-secret";
    static final String REFUNDS = "refunds.test-refunds-secret";

    static HttpClientStreamableHttpTransport transport(int port, String key) {
        return HttpClientStreamableHttpTransport
                .builder("http://localhost:" + port)
                .addHttpRequestCustomizer((request, method, uri, body, ctx) ->
                        request.header("X-API-Key", key))
                .build();
    }

    private TestKeys() {
    }
}
