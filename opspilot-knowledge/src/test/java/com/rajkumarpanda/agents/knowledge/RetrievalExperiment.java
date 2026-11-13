package com.rajkumarpanda.agents.knowledge;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.document.Document;
import org.springframework.ai.tokenizer.JTokkitTokenCountEstimator;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

/**
 * Not a test: retrieval quality per chunk size with real embeddings.
 * Run: mvn -pl opspilot-knowledge test -Dtest=RetrievalExperiment
 *      -Dexperiment=true -Dsurefire.failIfNoSpecifiedTests=false
 */
@EnabledIfSystemProperty(named = "experiment", matches = "true")
@SpringBootTest(properties = {
        "spring.ai.model.chat=none",
        "spring.ai.model.embedding=ollama",
        "spring.ai.ollama.embedding.model=mxbai-embed-large",
        "spring.ai.vectorstore.pgvector.dimensions=1024" })
@Import(PostgresTestContainer.class)
class RetrievalExperiment {

    @Autowired
    VectorStore vectorStore;

    @Autowired
    ResourceLoader resources;

    @Autowired
    JdbcClient jdbc;

    final JTokkitTokenCountEstimator tokens = new JTokkitTokenCountEstimator();

    final RestClient ollama = RestClient.create("http://localhost:11434");

    @Test
    void measure() {
        for (int chunkSize : new int[] { 800, 300, 150 }) {
            jdbc.sql("DELETE FROM vector_store").update();
            PolicyIngestion ingestion = new PolicyIngestion(vectorStore,
                    TokenTextSplitter.builder().withChunkSize(chunkSize)
                            .build(), resources);
            int chunks = ingestion.ingestAll();
            reportTruncation(chunkSize);

            int hit1 = 0;
            int hit4 = 0;
            long contextTokens = 0;
            for (GoldenQuestions golden : GoldenQuestions.ALL) {
                List<Document> found = vectorStore.similaritySearch(
                        SearchRequest.builder().query(golden.question())
                                .topK(4).build());
                int rank = rankOfAnswer(golden, found);
                hit1 += rank == 1 ? 1 : 0;
                hit4 += rank >= 1 ? 1 : 0;
                contextTokens += found.stream()
                        .mapToInt(d -> tokens.estimate(d.getText())).sum();
                System.out.printf("EXPERIMENT size %d rank %d score %.3f :: %s%n",
                        chunkSize, rank, found.getFirst().getScore(),
                        golden.question());
            }
            for (String question : GoldenQuestions.OFF_TOPIC) {
                Document top = vectorStore.similaritySearch(SearchRequest
                        .builder().query(question).topK(1).build()).getFirst();
                System.out.printf("EXPERIMENT size %d off-topic score %.3f "
                        + ":: %s%n", chunkSize, top.getScore(), question);
            }
            System.out.printf("EXPERIMENT SUMMARY size %d: %d chunks, "
                    + "hit@1 %d/%d, hit@4 %d/%d, context tokens per "
                    + "question %d%n", chunkSize, chunks, hit1,
                    GoldenQuestions.ALL.size(), hit4,
                    GoldenQuestions.ALL.size(),
                    contextTokens / GoldenQuestions.ALL.size());
        }
    }

    static int rankOfAnswer(GoldenQuestions golden, List<Document> found) {
        for (int i = 0; i < found.size(); i++) {
            Document d = found.get(i);
            if (golden.answeredBy((String) d.getMetadata().get("source"),
                    d.getText())) {
                return i + 1;
            }
        }
        return 0;
    }

    /** Asks Ollama how many tokens it actually embedded per chunk. */
    void reportTruncation(int chunkSize) {
        List<String> texts = jdbc.sql("SELECT content FROM vector_store")
                .query(String.class).list();
        int truncated = 0;
        int longest = 0;
        for (String text : texts) {
            Map<?, ?> reply = ollama.post().uri("/api/embed")
                    .body(Map.of("model", "mxbai-embed-large", "input", text))
                    .retrieve().body(Map.class);
            int used = ((Number) reply.get("prompt_eval_count")).intValue();
            longest = Math.max(longest, used);
            truncated += used >= 512 ? 1 : 0;
        }
        System.out.printf("EXPERIMENT size %d: %d chunks, longest %d model "
                + "tokens, %d at the 512 limit%n", chunkSize, texts.size(),
                longest, truncated);
    }
}
