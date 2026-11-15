package com.rajkumarpanda.agents.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.ai.document.Document;

import com.rajkumarpanda.agents.knowledge.PolicyPassages;

/** Checks the [n] markers in an answer against the passages it was given. */
final class CitationCheck {

    private static final Pattern MARKER = Pattern.compile("\\[(\\d{1,3})]");

    private CitationCheck() {
    }

    static PolicyAnswer check(String answer, List<Document> passages) {
        List<String> sources = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        Matcher marker = MARKER.matcher(answer);
        boolean cited = false;
        while (marker.find()) {
            cited = true;
            int n = Integer.parseInt(marker.group(1));
            if (n < 1 || n > passages.size()) {
                problems.add("cites [%d], but only %d passages were given"
                        .formatted(n, passages.size()));
            } else {
                String source = PolicyPassages.label(passages.get(n - 1));
                if (!sources.contains(source)) {
                    sources.add(source);
                }
            }
        }
        if (!cited && !passages.isEmpty()) {
            problems.add("no citation");
        }
        return new PolicyAnswer(answer, sources, problems);
    }
}
