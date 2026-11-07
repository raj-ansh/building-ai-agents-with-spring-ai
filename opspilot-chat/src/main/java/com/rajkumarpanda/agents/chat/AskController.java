package com.rajkumarpanda.agents.chat;

import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api")
class AskController {

    record IntentRequest(String message) {
    }

    record IntentResponse(IntentClassifier.Intent intent) {
    }

    record TriageRequest(String message) {
    }

    private final AskService askService;
    private final IntentClassifier intentClassifier;
    private final TriageService triageService;

    AskController(AskService askService, IntentClassifier intentClassifier,
            TriageService triageService) {
        this.askService = askService;
        this.intentClassifier = intentClassifier;
        this.triageService = triageService;
    }

    @PostMapping("/ask")
    AskResponse ask(@RequestBody AskRequest request) {
        return askService.ask(request);
    }

    /** One piece of a streamed answer, sent as JSON. */
    record Chunk(String text) {
    }

    /**
     * Server-Sent Events: one event per piece of the answer, then a
     * "done" event, so the browser knows not to reconnect.
     */
    @GetMapping(path = "/ask/stream",
            produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    Flux<ServerSentEvent<Chunk>> stream(@RequestParam String question,
            @RequestParam(required = false) String orderId) {
        return askService.stream(new AskRequest(question, orderId, false))
                .map(text -> ServerSentEvent.builder(new Chunk(text)).build())
                .concatWithValues(
                        ServerSentEvent.<Chunk>builder().event("done").build());
    }

    @PostMapping("/intent")
    IntentResponse intent(@RequestBody IntentRequest request) {
        return new IntentResponse(
                intentClassifier.classify(request.message()));
    }

    @PostMapping("/triage")
    TicketTriage triage(@RequestBody TriageRequest request) {
        return triageService.triage(request.message());
    }
}
