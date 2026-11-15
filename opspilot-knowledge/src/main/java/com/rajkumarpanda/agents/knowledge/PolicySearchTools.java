package com.rajkumarpanda.agents.knowledge;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Retrieval as a tool: the agent decides when to search the policies. */
@Component
public class PolicySearchTools {

    private static final Logger log =
            LoggerFactory.getLogger(PolicySearchTools.class);

    private final VectorStore vectorStore;
    private final SearchRequest customerSearch;

    public PolicySearchTools(VectorStore vectorStore,
            @Value("${opspilot.knowledge.top-k:4}") int topK,
            @Value("${opspilot.knowledge.min-similarity:0.5}")
            double minSimilarity) {
        this.vectorStore = vectorStore;
        this.customerSearch = SearchRequest.builder()
                .topK(topK)
                .similarityThreshold(minSimilarity)
                .filterExpression(new FilterExpressionBuilder()
                        .eq("audience", Policy.CUSTOMER).build())
                .build();
    }

    @Tool(name = "searchPolicies", description = """
            Search Kartly's customer policies: returns, refunds, delivery
            and warranty. Use it for every question about what Kartly
            allows, time limits or fees. Returns numbered passages; cite
            them in your answer as [1], [2].""")
    public String searchPolicies(
            @ToolParam(description = "What to look for, in a few words")
            String query) {
        log.info("tool searchPolicies({})", query);
        List<Document> found = vectorStore.similaritySearch(
                SearchRequest.from(customerSearch).query(query).build());
        return found.isEmpty() ? "No policy passage matches this search."
                : PolicyPassages.format(found);
    }
}
