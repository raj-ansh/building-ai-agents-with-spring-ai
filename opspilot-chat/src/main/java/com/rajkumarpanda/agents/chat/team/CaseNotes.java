package com.rajkumarpanda.agents.chat.team;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * The shared state of one request: what each agent was asked and what it
 * answered. Code writes it, not the models, and every specialist gets the
 * facts found so far instead of the whole conversation.
 */
public final class CaseNotes {

    /** One question to one agent, its answer, and how long it took. */
    public record Note(String agent, String question, String answer,
            long millis) {
    }

    private final List<Note> notes = new CopyOnWriteArrayList<>();

    void add(Note note) {
        notes.add(note);
    }

    public List<Note> notes() {
        return List.copyOf(notes);
    }

    /** The question, preceded by what other agents have found. */
    String withFacts(String question) {
        if (notes.isEmpty()) {
            return question;
        }
        String facts = notes.stream()
                .map(n -> "- " + n.agent() + ": " + n.answer())
                .collect(Collectors.joining("\n"));
        return "Facts found so far by other agents:\n" + facts
                + "\n\nQuestion: " + question;
    }
}
