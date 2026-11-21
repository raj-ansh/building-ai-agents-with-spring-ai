package com.rajkumarpanda.agents.chat.brief;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff")
class CaseBriefController {

    record BriefRequest(String request) {
    }

    private final CaseBriefService briefs;

    CaseBriefController(CaseBriefService briefs) {
        this.briefs = briefs;
    }

    /**
     * DEMO ONLY: a staff endpoint without staff login, and the customer
     * from a header. Chapter 19 secures both.
     */
    @PostMapping("/brief")
    CaseBrief brief(@RequestHeader("X-Customer-Id") Long customerId,
            @RequestBody BriefRequest request) {
        return briefs.brief(customerId, request.request());
    }
}
