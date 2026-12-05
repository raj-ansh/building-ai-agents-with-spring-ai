package com.rajkumarpanda.agents.chat;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.rajkumarpanda.agents.chat.rollout.RolloutService;
import com.rajkumarpanda.agents.chat.security.CustomerId;
import com.rajkumarpanda.agents.memory.ConversationIds;
import com.rajkumarpanda.agents.memory.CustomerPreferences;
import com.rajkumarpanda.agents.memory.ForgetMeService;
import com.rajkumarpanda.agents.memory.PreferenceKey;

/** Conversations of the signed-in customer (Chapter 19). */
@RestController
@RequestMapping("/api")
class ConversationController {

    record NewConversation(String conversationId) {
    }

    record MessageRequest(String message) {
    }

    // Chapter 23: the rollout decides who talks to the agent.
    private final RolloutService conversations;
    private final CustomerPreferences preferences;
    private final ForgetMeService forgetMe;

    ConversationController(RolloutService conversations,
            CustomerPreferences preferences, ForgetMeService forgetMe) {
        this.conversations = conversations;
        this.preferences = preferences;
        this.forgetMe = forgetMe;
    }

    @PostMapping("/conversations")
    NewConversation start() {
        return new NewConversation(ConversationIds.newConversation());
    }

    @PostMapping("/conversations/{id}/messages")
    AgentResponse send(@CustomerId Long customerId,
            @PathVariable String id, @RequestBody MessageRequest request) {
        return conversations.send(customerId, id, request.message());
    }

    @GetMapping("/me/preferences")
    Map<PreferenceKey, String> preferences(
            @CustomerId Long customerId) {
        return preferences.of(customerId);
    }

    @DeleteMapping("/me/memory")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forgetMe(@CustomerId Long customerId) {
        forgetMe.forget(customerId);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    String badRequest(IllegalArgumentException e) {
        return e.getMessage();
    }
}
