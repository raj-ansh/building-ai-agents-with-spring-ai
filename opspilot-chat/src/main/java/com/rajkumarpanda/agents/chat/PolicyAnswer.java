package com.rajkumarpanda.agents.chat;

import java.util.List;

/**
 * An answer and the policy pages that were retrieved for it. "Retrieved"
 * is not "used": Chapter 10 adds citations the model must give.
 */
public record PolicyAnswer(String answer, List<String> sources) {
}
