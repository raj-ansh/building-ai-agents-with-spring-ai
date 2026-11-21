package com.rajkumarpanda.agents.chat.brief;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/** The orchestrator's plan: the tasks that the brief needs. */
public record BriefPlan(
        @JsonPropertyDescription("The tasks, at most six")
        List<BriefTask> tasks) {
}
