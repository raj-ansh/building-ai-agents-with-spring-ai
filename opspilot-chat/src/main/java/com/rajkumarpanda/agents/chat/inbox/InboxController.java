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
     * Staff and mail systems only (Chapter 19): the caller has already
     * matched the email to a customer, so the ID is a parameter here.
     */
    @PostMapping("/inbox")
    InboxResult handle(@RequestHeader("X-Customer-Id") Long customerId,
            @RequestBody InboxRequest request) {
        return inbox.handle(customerId, request.message());
    }
}
