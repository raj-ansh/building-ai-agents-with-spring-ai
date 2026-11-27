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
     * Staff only (Chapter 19). Staff act for any customer, so the
     * customer ID is a parameter here, from a trusted caller.
     */
    @PostMapping("/brief")
    CaseBrief brief(@RequestHeader("X-Customer-Id") Long customerId,
            @RequestBody BriefRequest request) {
        return briefs.brief(customerId, request.request());
    }
}
