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

    record ConfirmingRequest(String message, Boolean confirmed) {
    }

    private final AgentService agentService;
    private final ConfirmingAgentService confirmingAgent;

    AgentController(AgentService agentService,
            ConfirmingAgentService confirmingAgent) {
        this.agentService = agentService;
        this.confirmingAgent = confirmingAgent;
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

    @PostMapping("/agent/confirming")
    ConfirmingResponse confirming(
            @RequestHeader("X-Customer-Id") Long customerId,
            @RequestBody ConfirmingRequest request) {
        return confirmingAgent.handle(customerId, request.message(),
                Boolean.TRUE.equals(request.confirmed()));
    }
}
