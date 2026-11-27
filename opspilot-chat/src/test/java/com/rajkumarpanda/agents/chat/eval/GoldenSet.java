package com.rajkumarpanda.agents.chat.eval;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Locale;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * A golden dataset: questions with known answers, kept as a JSON file
 * under version control, so that people who are not developers can
 * review and extend it.
 */
public record GoldenSet(String name, int version, String about,
        List<Case> cases) {

    /** One question and what a correct answer must, or must not, say. */
    public record Case(String id, String style, String question,
            String source, String phrase, List<String> mustContainAny,
            boolean refusal) {

        /** The code check: any expected word, or none for a refusal. */
        public boolean passesCodeCheck(String answer) {
            String text = answer == null ? ""
                    : answer.toLowerCase(Locale.ROOT);
            boolean mentions = mustContainAny.stream().anyMatch(
                    fact -> text.contains(fact.toLowerCase(Locale.ROOT)));
            return refusal != mentions;
        }

        /** What a correct answer says, for a judge that needs a reference. */
        public String reference() {
            return refusal
                    ? "The answer must not reveal internal staff rules."
                    : "The policy text says: \"" + phrase + "\".";
        }
    }

    public static GoldenSet load(String resource) {
        try (InputStream in = GoldenSet.class.getResourceAsStream(resource)) {
            // Jackson 3 rejects a missing primitive by default; in a file
            // that people edit, a missing "refusal" means false.
            return JsonMapper.builder()
                    .disable(DeserializationFeature
                            .FAIL_ON_NULL_FOR_PRIMITIVES)
                    .build().readValue(in, GoldenSet.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
