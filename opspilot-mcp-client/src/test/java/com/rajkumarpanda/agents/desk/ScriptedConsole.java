package com.rajkumarpanda.agents.desk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** A person at the desk who gives prepared answers, for tests. */
class ScriptedConsole implements StaffConsole {

    private final Deque<String> answers = new ArrayDeque<>();
    private final List<String> shown = new ArrayList<>();

    synchronized void answers(String... next) {
        answers.clear();
        answers.addAll(List.of(next));
        shown.clear();
    }

    synchronized String shown() {
        return String.join("\n", shown);
    }

    @Override
    public synchronized void show(String text) {
        shown.add(text);
    }

    @Override
    public synchronized String ask(String question) {
        shown.add(question);
        return answers.poll();
    }
}
