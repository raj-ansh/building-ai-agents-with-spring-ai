package com.rajkumarpanda.agents.chat.team;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.knowledge.PolicySearchTools;

/** A specialist: knows Kartly's customer policies (Chapter 10's search). */
@Component
public class PolicyAgent {

    static final String SYSTEM = """
            You are Kartly's policy specialist. Search the policies with
            searchPolicies, then answer in two or three sentences, only
            from the passages you found. If no passage answers the
            question, say that the policies do not cover it.""";

    private final ChatClient chatClient;
    private final PolicySearchTools policySearch;

    public PolicyAgent(ChatClient chatClient,
            PolicySearchTools policySearch) {
        this.chatClient = chatClient.mutate().defaultSystem(SYSTEM).build();
        this.policySearch = policySearch;
    }

    public String ask(String question, CaseNotes notes) {
        return chatClient.prompt()
                .user(notes.withFacts(question))
                .tools(policySearch)
                .call()
                .content();
    }
}
