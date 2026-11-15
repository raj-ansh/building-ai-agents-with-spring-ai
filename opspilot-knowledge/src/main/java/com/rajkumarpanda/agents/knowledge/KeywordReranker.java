package com.rajkumarpanda.agents.knowledge;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;

/**
 * A second, cheaper opinion on the retrieved chunks: the vector score plus
 * a bonus for each question word a chunk contains. Rare words (found in
 * few of the candidates) count more. Keeps the best {@code keep} chunks.
 */
public class KeywordReranker implements DocumentPostProcessor {

    private static final Set<String> STOP_WORDS = Set.of("the", "and",
            "for", "you", "your", "can", "what", "how", "does", "did", "will",
            "with", "this", "that", "are", "have", "has", "not", "any",
            "about");

    private final int keep;
    private final double weight;

    public KeywordReranker(int keep, double weight) {
        this.keep = keep;
        this.weight = weight;
    }

    @Override
    public List<Document> process(Query query, List<Document> documents) {
        Set<String> asked = words(query.text());
        Map<String, Long> foundIn = documents.stream()
                .flatMap(d -> words(d.getText()).stream())
                .filter(asked::contains)
                .collect(Collectors.groupingBy(Function.identity(),
                        Collectors.counting()));
        return documents.stream()
                .sorted(Comparator.comparingDouble((Document d) ->
                        score(d, asked, foundIn, documents.size())).reversed())
                .limit(keep)
                .toList();
    }

    private double score(Document chunk, Set<String> asked,
            Map<String, Long> foundIn, int candidates) {
        Set<String> words = words(chunk.getText());
        double bonus = asked.stream().filter(words::contains)
                .mapToDouble(w -> Math.log(1.0 + (double) candidates
                        / foundIn.get(w)))
                .sum() / Math.max(1, asked.size());
        double vector = chunk.getScore() != null ? chunk.getScore() : 0.0;
        return vector + weight * bonus;
    }

    static Set<String> words(String text) {
        return Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(w -> w.length() > 2 && !STOP_WORDS.contains(w))
                .collect(Collectors.toSet());
    }
}
