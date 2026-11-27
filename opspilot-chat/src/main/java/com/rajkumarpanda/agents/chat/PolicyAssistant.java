package com.rajkumarpanda.agents.chat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Answers policy questions from the policy PDFs, with checked citations. */
@Service
public class PolicyAssistant {

    private final ChatClient chatClient;
    private final String systemPrompt;
    private final Advisor forCustomers;
    private final Advisor forStaff;

    public PolicyAssistant(ChatClient chatClient, PolicyRag rag,
            PromptLibrary prompts,
            @Value("${opspilot.knowledge.rewrite:false}") boolean rewrite,
            @Value("${opspilot.knowledge.multi-query:false}") boolean multi,
            @Value("${opspilot.knowledge.rerank:false}") boolean rerank) {
        this.chatClient = chatClient;
        PolicyRag.Steps steps = new PolicyRag.Steps(rewrite, multi, rerank);
        this.forCustomers = rag.forCustomers(steps);
        this.forStaff = rag.forStaff(steps);
        try {
            this.systemPrompt = prompts.get(PromptLibrary.POLICY_SYSTEM)
                    .getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public PolicyAnswer askAsCustomer(String question) {
        return ask(question, forCustomers);
    }

    /** An answer and the passages it was based on, for evaluation. */
    public record Grounded(String answer, List<Document> passages) {
    }

    /** A customer answer with its retrieved passages (Chapter 18). */
    public Grounded askAsCustomerWithContext(String question) {
        ChatResponse response = respond(question, forCustomers);
        return new Grounded(response.getResult().getOutput().getText(),
                response.getMetadata().getOrDefault(
                        RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT,
                        List.of()));
    }

    public PolicyAnswer askAsStaff(String question) {
        return ask(question, forStaff);
    }

    PolicyAnswer ask(String question, Advisor rag) {
        ChatResponse response = respond(question, rag);
        List<Document> passages = response.getMetadata().getOrDefault(
                RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT, List.of());
        return CitationCheck.check(
                response.getResult().getOutput().getText(), passages);
    }

    ChatResponse respond(String question, Advisor rag) {
        return chatClient.prompt()
                .system(systemPrompt)
                .user(question)
                .advisors(rag)
                .call()
                .chatResponse();
    }
}
