package com.rajkumarpanda.agents.chat;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class AskController {

    record IntentRequest(String message) {
    }

    record IntentResponse(IntentClassifier.Intent intent) {
    }

    private final AskService askService;
    private final IntentClassifier intentClassifier;

    AskController(AskService askService, IntentClassifier intentClassifier) {
        this.askService = askService;
        this.intentClassifier = intentClassifier;
    }

    @PostMapping("/ask")
    AskResponse ask(@RequestBody AskRequest request) {
        return askService.ask(request);
    }

    @PostMapping("/intent")
    IntentResponse intent(@RequestBody IntentRequest request) {
        return new IntentResponse(
                intentClassifier.classify(request.message()));
    }
}
