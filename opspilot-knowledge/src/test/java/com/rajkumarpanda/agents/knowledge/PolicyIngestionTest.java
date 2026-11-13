package com.rajkumarpanda.agents.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Ingestion and filters against a real pgvector, with fake embeddings. */
@SpringBootTest(properties = {
        "spring.ai.vectorstore.pgvector.dimensions=1024",
        "spring.ai.vectorstore.pgvector.schema-validation=true" })
@Import({ PostgresTestContainer.class,
        PolicyIngestionTest.FakeEmbeddings.class })
class PolicyIngestionTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeEmbeddings {
        @Bean
        WordHashEmbeddingModel embeddingModel() {
            return new WordHashEmbeddingModel();
        }
    }

    @Autowired
    PolicyIngestion ingestion;

    @Autowired
    VectorStore vectorStore;

    @Autowired
    WordHashEmbeddingModel embeddings;

    @Autowired
    JdbcClient jdbc;

    @AfterEach
    void modelWorksAgain() {
        embeddings.fail(false);
    }

    long chunksOf(String file) {
        return jdbc.sql("""
                SELECT count(*) FROM vector_store
                WHERE metadata->>'source' = :file
                """).param("file", file).query(Long.class).single();
    }

    @Test
    void ingestingTwiceKeepsOneCopy() {
        Policy returns = Policy.ALL.getFirst();

        int chunks = ingestion.ingest(returns);
        ingestion.ingest(returns);

        assertThat(chunks).isGreaterThan(2);
        assertThat(chunksOf(returns.file())).isEqualTo(chunks);
    }

    @Test
    void everyChunkKnowsItsSourceAudienceAndPage() {
        ingestion.ingest(Policy.ALL.getFirst());

        List<Document> found = vectorStore.similaritySearch(SearchRequest
                .builder().query("refund to the original payment method")
                .filterExpression("source == 'returns-and-refunds.pdf'")
                .topK(10).build());

        assertThat(found).isNotEmpty().allSatisfy(chunk -> {
            assertThat(chunk.getMetadata())
                    .containsEntry("source", "returns-and-refunds.pdf")
                    .containsEntry("audience", "customer")
                    .containsKey("page_number");
        });
    }

    @Test
    void aFailedIngestKeepsTheOldChunks() {
        Policy warranty = Policy.ALL.get(2);
        int before = ingestion.ingest(warranty);
        embeddings.fail(true);

        assertThatThrownBy(() -> ingestion.ingest(warranty))
                .hasMessageContaining("unavailable");

        // The delete was rolled back with the failed insert.
        assertThat(chunksOf(warranty.file())).isEqualTo(before);
    }

    @Test
    void theFilterKeepsStaffPoliciesFromCustomers() {
        ingestion.ingestAll();
        String question = "Who approves a refund of 25000 rupees?";

        List<Document> forCustomers = vectorStore.similaritySearch(
                SearchRequest.builder().query(question).topK(10)
                        .filterExpression("audience == 'customer'").build());
        List<Document> forStaff = vectorStore.similaritySearch(
                SearchRequest.builder().query(question).topK(10).build());

        assertThat(forCustomers).extracting(d -> d.getMetadata().get("source"))
                .isNotEmpty().doesNotContain("staff-refund-handbook.pdf");
        assertThat(forStaff).extracting(d -> d.getMetadata().get("source"))
                .contains("staff-refund-handbook.pdf");
    }
}
