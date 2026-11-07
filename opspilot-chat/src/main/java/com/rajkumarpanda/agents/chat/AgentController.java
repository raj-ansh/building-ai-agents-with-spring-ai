package com.rajkumarpanda.agents.chat;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class AgentController {

    record AgentRequest(String message) {
    }

    private final AgentService agentService;

    AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    /**
     * DEMO ONLY: the customer ID comes from a request header. Anyone can
     * send any ID. Chapter 19 takes it from Spring Security instead.
     */
    @PostMapping("/agent")
    AgentResponse agent(@RequestHeader("X-Customer-Id") Long customerId,
            @RequestBody AgentRequest request) {
        return agentService.handle(customerId, request.message());
    }
}
