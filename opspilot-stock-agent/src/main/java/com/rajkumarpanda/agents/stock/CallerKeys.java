package com.rajkumarpanda.agents.stock;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Who may talk to this agent: every A2A call needs a known API key in
 * X-API-Key. The Agent Card stays public, so that clients can discover
 * the agent before they call it.
 */
@Component
class CallerKeys extends OncePerRequestFilter {

    static final String HEADER = "X-API-Key";

    private static final Logger log =
            LoggerFactory.getLogger(CallerKeys.class);

    private final Map<String, byte[]> keys;          // caller -> key

    CallerKeys(StockAgentProperties props) {
        // A blank key (an unset environment variable) switches it off.
        this.keys = props.callerKeys().entrySet().stream()
                .filter(e -> e.getValue() != null && !e.getValue().isBlank())
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        e -> e.getValue().getBytes(StandardCharsets.UTF_8)));
        log.info("A2A callers with a key: {}", keys.keySet());
    }

    /** The calling agent's name, or null if its key is missing or wrong. */
    @Nullable String caller(@Nullable String sentKey) {
        if (sentKey == null) {
            return null;
        }
        byte[] sent = sentKey.getBytes(StandardCharsets.UTF_8);
        return keys.entrySet().stream()
                .filter(e -> MessageDigest.isEqual(sent, e.getValue()))
                .map(Map.Entry::getKey)
                .findFirst().orElse(null);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Discovery is public: the Agent Card holds no secrets.
        return HttpMethod.GET.matches(request.getMethod())
                && (request.getRequestURI().equals("/card")
                || request.getRequestURI().startsWith("/.well-known/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
            HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String caller = caller(request.getHeader(HEADER));
        if (caller == null) {
            log.warn("Refused an A2A call without a valid {}", HEADER);
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        log.info("A2A call from {}", caller);
        chain.doFilter(request, response);
    }
}
