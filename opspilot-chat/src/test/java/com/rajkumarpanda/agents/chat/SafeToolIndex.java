package com.rajkumarpanda.agents.chat;

import org.springframework.ai.tool.toolsearch.ToolIndex;
import org.springframework.ai.tool.toolsearch.ToolReference;
import org.springframework.ai.tool.toolsearch.ToolSearchRequest;
import org.springframework.ai.tool.toolsearch.ToolSearchResponse;

/**
 * The model can pass its own maxResults to toolSearchTool, and a weak model
 * may send 0. Lucene rejects that, and the error ends the whole request.
 * This wrapper ignores values that make no sense.
 */
class SafeToolIndex implements ToolIndex {

    private final ToolIndex delegate;
    private final int defaultMaxResults;

    SafeToolIndex(ToolIndex delegate, int defaultMaxResults) {
        this.delegate = delegate;
        this.defaultMaxResults = defaultMaxResults;
    }

    @Override
    public ToolSearchResponse search(ToolSearchRequest request) {
        Integer asked = request.maxResults();
        int maxResults = (asked == null || asked < 1)
                ? defaultMaxResults : asked;
        return delegate.search(new ToolSearchRequest(request.sessionId(),
                request.query(), maxResults, request.categoryFilter()));
    }

    @Override
    public void indexTool(String sessionId, ToolReference toolReference) {
        delegate.indexTool(sessionId, toolReference);
    }

    @Override
    public void clearIndex(String sessionId) {
        delegate.clearIndex(sessionId);
    }
}
