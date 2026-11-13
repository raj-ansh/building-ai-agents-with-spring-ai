package com.rajkumarpanda.agents.knowledge;

import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Retrieval for customers (customer policies only) and for staff. */
@Component
public class PolicyAdvisors {

    private final QuestionAnswerAdvisor forCustomers;
    private final QuestionAnswerAdvisor forStaff;

    public PolicyAdvisors(VectorStore vectorStore,
            @Value("${opspilot.knowledge.top-k:4}") int topK,
            @Value("${opspilot.knowledge.min-similarity:0.5}")
            double minSimilarity) {
        this.forStaff = advisor(vectorStore, SearchRequest.builder()
                .topK(topK)
                .similarityThreshold(minSimilarity));
        this.forCustomers = advisor(vectorStore, SearchRequest.builder()
                .topK(topK)
                .similarityThreshold(minSimilarity)
                // Set here, on the server. Never take a filter from a request.
                .filterExpression(new FilterExpressionBuilder()
                        .eq("audience", Policy.CUSTOMER).build()));
    }

    private static QuestionAnswerAdvisor advisor(VectorStore vectorStore,
            SearchRequest.Builder search) {
        return QuestionAnswerAdvisor.builder(vectorStore)
                .searchRequest(search.build())
                .build();
    }

    public QuestionAnswerAdvisor forCustomers() {
        return forCustomers;
    }

    public QuestionAnswerAdvisor forStaff() {
        return forStaff;
    }
}
