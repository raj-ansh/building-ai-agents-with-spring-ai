package com.rajkumarpanda.agents.chat.team;

import java.util.List;

/** The reply to the customer, and how the team got there. */
public record TeamAnswer(String design, String answer,
        List<CaseNotes.Note> notes, boolean limitReached) {
}
