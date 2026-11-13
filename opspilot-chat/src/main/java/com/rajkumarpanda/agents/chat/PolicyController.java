package com.rajkumarpanda.agents.chat;

import java.util.Map;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rajkumarpanda.agents.knowledge.PolicyIngestion;

/**
 * Policy questions. DEMO ONLY: the staff and admin endpoints are open
 * until Chapter 19 protects them with Spring Security.
 */
@RestController
@RequestMapping("/api")
class PolicyController {

    record PolicyQuestion(String question) {
    }

    private final PolicyAssistant assistant;
    private final PolicyIngestion ingestion;

    PolicyController(PolicyAssistant assistant, PolicyIngestion ingestion) {
        this.assistant = assistant;
        this.ingestion = ingestion;
    }

    @PostMapping("/policies/ask")
    PolicyAnswer askAsCustomer(@RequestBody PolicyQuestion request) {
        return assistant.askAsCustomer(request.question());
    }

    @PostMapping("/staff/policies/ask")
    PolicyAnswer askAsStaff(@RequestBody PolicyQuestion request) {
        return assistant.askAsStaff(request.question());
    }

    @PostMapping("/admin/policies/ingest")
    Map<String, Integer> ingest() {
        return Map.of("chunks", ingestion.ingestAll());
    }
}
