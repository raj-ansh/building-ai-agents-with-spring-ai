package com.rajkumarpanda.agents.chat.rollout;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rajkumarpanda.agents.chat.rollout.HandoverLog.Handover;
import com.rajkumarpanda.agents.chat.rollout.HandoverLog.Summary;

/** Staff only (Chapter 19): messages to answer, and drafts to judge. */
@RestController
@RequestMapping("/api/staff/handovers")
class HandoverController {

    record Review(boolean fitToSend) {
    }

    private final HandoverLog handovers;

    HandoverController(HandoverLog handovers) {
        this.handovers = handovers;
    }

    @GetMapping
    List<Handover> waiting() {
        return handovers.waiting();
    }

    /** Would you have sent the agent's draft as it is? */
    @PostMapping("/{id}/review")
    ResponseEntity<Void> review(@PathVariable long id,
            @RequestBody Review review) {
        return handovers.review(id, review.fitToSend())
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @GetMapping("/summary")
    Summary summary() {
        return handovers.summary();
    }
}
