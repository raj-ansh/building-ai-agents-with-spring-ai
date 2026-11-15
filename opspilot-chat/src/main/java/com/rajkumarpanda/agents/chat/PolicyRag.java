package com.rajkumarpanda.agents.chat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;
import org.springframework.ai.rag.preretrieval.query.expansion.MultiQueryExpander;
import org.springframework.ai.rag.preretrieval.query.transformation.RewriteQueryTransformer;
import org.springframework.ai.rag.retrieval.search.VectorStoreDocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.knowledge.KeywordReranker;
import com.rajkumarpanda.agents.knowledge.Policy;
import com.rajkumarpanda.agents.knowledge.PolicyPassages;

/** Builds the retrieval pipeline, one step at a time. */
@Component
public class PolicyRag {

    /** Which optional steps to run. Chapter 10 measures each one. */
    public record Steps(boolean rewrite, boolean multiQuery, boolean rerank) {
        public static final Steps NONE = new Steps(false, false, false);
    }

    private static final Filter.Expression CUSTOMERS =
            new FilterExpressionBuilder().eq("audience", Policy.CUSTOMER)
                    .build();

    private final VectorStore vectorStore;
    private final ChatClient.Builder chatClientBuilder;
    private final PromptTemplate citedAnswer;
    private final int topK;
    private final double minSimilarity;

    public PolicyRag(VectorStore vectorStore,
            ChatClient.Builder chatClientBuilder, PromptLibrary prompts,
            @Value("${opspilot.knowledge.top-k:4}") int topK,
            @Value("${opspilot.knowledge.min-similarity:0.5}")
            double minSimilarity) {
        this.vectorStore = vectorStore;
        this.chatClientBuilder = chatClientBuilder;
        this.citedAnswer = new PromptTemplate(read(prompts));
        this.topK = topK;
        this.minSimilarity = minSimilarity;
    }

    public RetrievalAugmentationAdvisor forCustomers(Steps steps) {
        return build(steps, CUSTOMERS);
    }

    public RetrievalAugmentationAdvisor forStaff(Steps steps) {
        return build(steps, null);
    }

    private RetrievalAugmentationAdvisor build(Steps steps,
            Filter.Expression filter) {
        // Re-ranking needs more candidates to choose from.
        int candidates = steps.rerank() ? topK * 2 : topK;
        VectorStoreDocumentRetriever.Builder retriever =
                VectorStoreDocumentRetriever.builder()
                        .vectorStore(vectorStore)
                        .topK(candidates)
                        .similarityThreshold(minSimilarity);
        if (filter != null) {
            retriever.filterExpression(filter);
        }
        RetrievalAugmentationAdvisor.Builder rag =
                RetrievalAugmentationAdvisor.builder()
                        .documentRetriever(retriever.build())
                        // Several queries can return many chunks: keep topK.
                        .documentPostProcessors(new KeywordReranker(topK,
                                steps.rerank() ? 0.5 : 0.0))
                        .queryAugmenter(ContextualQueryAugmenter.builder()
                                .promptTemplate(citedAnswer)
                                .documentFormatter(PolicyPassages::format)
                                .build());
        if (steps.rewrite()) {
            rag.queryTransformers(RewriteQueryTransformer.builder()
                    .chatClientBuilder(chatClientBuilder.clone())
                    .build());
        }
        if (steps.multiQuery()) {
            rag.queryExpander(MultiQueryExpander.builder()
                    .chatClientBuilder(chatClientBuilder.clone())
                    .numberOfQueries(3)
                    .build());
        }
        return rag.build();
    }

    private static String read(PromptLibrary prompts) {
        try {
            return prompts.get(PromptLibrary.POLICY_RAG)
                    .getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
