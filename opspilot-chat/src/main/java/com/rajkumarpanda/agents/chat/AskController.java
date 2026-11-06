package com.rajkumarpanda.agents.chat;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class AskController {

    private final AskService askService;

    AskController(AskService askService) {
        this.askService = askService;
    }

    @PostMapping("/ask")
    AskResponse ask(@RequestBody AskRequest request) {
        return askService.ask(request);
    }
}
