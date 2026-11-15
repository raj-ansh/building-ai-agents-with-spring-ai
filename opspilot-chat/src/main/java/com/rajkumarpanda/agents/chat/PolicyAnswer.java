package com.rajkumarpanda.agents.chat;

import java.util.List;

/**
 * An answer, the passages it cites, and anything wrong with its citations.
 * An empty problems list does not prove the answer right; it proves that
 * every citation points at a passage the model was given.
 */
public record PolicyAnswer(String answer, List<String> sources,
        List<String> problems) {
}
