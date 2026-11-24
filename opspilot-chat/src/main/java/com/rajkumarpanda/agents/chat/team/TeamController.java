package com.rajkumarpanda.agents.chat.team;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The three designs side by side, for comparing them on one message. */
@RestController
@RequestMapping("/api/team")
@EnableConfigurationProperties(TeamProperties.class)
class TeamController {

    record TeamRequest(String message) {
    }

    private final OneAgent oneAgent;
    private final SupervisorAgent supervisor;
    private final HandoffDesk handoff;

    TeamController(OneAgent oneAgent, SupervisorAgent supervisor,
            HandoffDesk handoff) {
        this.oneAgent = oneAgent;
        this.supervisor = supervisor;
        this.handoff = handoff;
    }

    /** DEMO ONLY: the customer from a header. Chapter 19 secures it. */
    @PostMapping("/{design}")
    TeamAnswer ask(@PathVariable String design,
            @RequestHeader("X-Customer-Id") Long customerId,
            @RequestBody TeamRequest request) {
        return switch (design) {
            case "one-agent" -> oneAgent.handle(customerId, request.message());
            case "supervisor" ->
                    supervisor.handle(customerId, request.message());
            case "handoff" -> handoff.handle(customerId, request.message());
            default -> throw new IllegalArgumentException(
                    "Unknown design: " + design);
        };
    }
}
