package com.rajkumarpanda.agents.chat.brief;

import java.util.List;

import com.rajkumarpanda.agents.chat.inbox.Step;

/**
 * A brief for a support agent, and everything that produced it.
 *
 * @param brief     the text for the support agent
 * @param results   each accepted task and what its worker found
 * @param rejected  tasks the plan asked for that code refused, and why
 * @param steps     every step, with its time and tokens
 */
public record CaseBrief(String brief, List<TaskResult> results,
        List<String> rejected, List<Step> steps) {

    /** One task and its worker's answer. */
    public record TaskResult(BriefTask task, String result) {
    }
}
