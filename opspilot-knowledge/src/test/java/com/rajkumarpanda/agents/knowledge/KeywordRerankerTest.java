package com.rajkumarpanda.agents.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;

class KeywordRerankerTest {

    static Document chunk(String id, String text, double score) {
        return Document.builder().id(id).text(text).score(score).build();
    }

    @Test
    void aChunkWithTheQuestionsRareWordsMovesUp() {
        List<Document> retrieved = List.of(
                chunk("a", "Refunds go back to the original payment method.",
                        0.70),
                chunk("b", "Large furniture returned for a change of mind "
                        + "has a pickup fee of 499 rupees.", 0.66),
                chunk("c", "Refunds to a wallet arrive within one hour.",
                        0.65));

        List<Document> reranked = new KeywordReranker(2, 0.5).process(
                new Query("Is there a pickup fee for returning a sofa?"),
                retrieved);

        assertThat(reranked).extracting(Document::getId)
                .containsExactly("b", "a");
    }

    @Test
    void withNoWeightItOnlyKeepsTheBestByVectorScore() {
        List<Document> retrieved = List.of(chunk("a", "one", 0.5),
                chunk("b", "two", 0.9), chunk("c", "three", 0.7));

        List<Document> kept = new KeywordReranker(2, 0.0)
                .process(new Query("two"), retrieved);

        assertThat(kept).extracting(Document::getId)
                .containsExactly("b", "c");
    }
}
