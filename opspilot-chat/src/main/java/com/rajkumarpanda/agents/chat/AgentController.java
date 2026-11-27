package com.rajkumarpanda.agents.chat;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rajkumarpanda.agents.chat.security.CustomerId;

@RestController
@RequestMapping("/api")
class AgentController {

    record AgentRequest(String message) {
    }

    private final AgentService agentService;
    private final ConfirmingAgentService confirmingAgent;

    AgentController(AgentService agentService,
            ConfirmingAgentService confirmingAgent) {
        this.agentService = agentService;
        this.confirmingAgent = confirmingAgent;
    }

    /** The customer is the signed-in user (Chapter 19), never a header. */
    @PostMapping("/agent")
    AgentResponse agent(@CustomerId Long customerId,
            @RequestBody AgentRequest request) {
        return agentService.handle(customerId, request.message());
    }

    @PostMapping("/agent/confirming")
    ConfirmingResponse confirming(
            @CustomerId Long customerId,
            @RequestBody AgentRequest request) {
        return confirmingAgent.handle(customerId, request.message());
    }

    @PostMapping("/agent/confirming/{pendingCallId}")
    ConfirmingResponse confirm(
            @CustomerId Long customerId,
            @PathVariable UUID pendingCallId) {
        return confirmingAgent.confirm(customerId, pendingCallId);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    String badRequest(IllegalArgumentException e) {
        return e.getMessage();
    }
}
