package com.rajkumarpanda.agents.chat.inbox;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class InboxController {

    record InboxRequest(String message) {
    }

    private final InboxWorkflow inbox;

    InboxController(InboxWorkflow inbox) {
        this.inbox = inbox;
    }

    /**
     * DEMO ONLY: the customer ID comes from a request header, as for
     * /api/agent (Chapter 6). Chapter 19 takes it from Spring Security.
     */
    @PostMapping("/inbox")
    InboxResult handle(@RequestHeader("X-Customer-Id") Long customerId,
            @RequestBody InboxRequest request) {
        return inbox.handle(customerId, request.message());
    }
}
