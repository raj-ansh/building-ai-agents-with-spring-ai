package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

class CitationCheckTest {

    static final List<Document> PASSAGES = List.of(
            passage("returns-and-refunds.pdf", 1),
            passage("warranty.pdf", 2));

    static Document passage(String source, int page) {
        return new Document("text", Map.of("source", source,
                "page_number", page));
    }

    @Test
    void citedPassagesBecomeTheSources() {
        PolicyAnswer answer = CitationCheck.check(
                "You have 30 days [1]. Lamps have a 1-year warranty [2][1].",
                PASSAGES);

        assertThat(answer.sources()).containsExactly(
                "returns-and-refunds.pdf, page 1", "warranty.pdf, page 2");
        assertThat(answer.problems()).isEmpty();
    }

    @Test
    void aCitationOfAPassageThatWasNotGivenIsAProblem() {
        PolicyAnswer answer = CitationCheck.check("You have 30 days [3].",
                PASSAGES);

        assertThat(answer.sources()).isEmpty();
        assertThat(answer.problems())
                .containsExactly("cites [3], but only 2 passages were given");
    }

    @Test
    void anAnswerWithoutCitationsIsFlagged() {
        assertThat(CitationCheck.check("You have 30 days.", PASSAGES)
                .problems()).containsExactly("no citation");
        assertThat(CitationCheck.check("I do not know.", List.of())
                .problems()).isEmpty();
    }
}
