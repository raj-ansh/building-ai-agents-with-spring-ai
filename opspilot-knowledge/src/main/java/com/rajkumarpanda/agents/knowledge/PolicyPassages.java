package com.rajkumarpanda.agents.knowledge;

import java.util.List;

import org.springframework.ai.document.Document;

/** Numbered passages that a model can cite as [1], [2], and so on. */
public final class PolicyPassages {

    private PolicyPassages() {
    }

    public static String format(List<Document> chunks) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            Document chunk = chunks.get(i);
            text.append('[').append(i + 1).append("] ")
                    .append(label(chunk)).append('\n')
                    .append(chunk.getText()).append("\n\n");
        }
        return text.toString().strip();
    }

    public static String label(Document chunk) {
        return chunk.getMetadata().get("source") + ", page "
                + chunk.getMetadata().get("page_number");
    }
}
