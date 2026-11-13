package com.rajkumarpanda.agents.chat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.knowledge.PolicyAdvisors;

/** Answers policy questions from the policy PDFs (RAG). */
@Service
public class PolicyAssistant {

    private final ChatClient chatClient;
    private final PolicyAdvisors advisors;
    private final String systemPrompt;

    public PolicyAssistant(ChatClient chatClient, PolicyAdvisors advisors,
            PromptLibrary prompts) {
        this.chatClient = chatClient;
        this.advisors = advisors;
        try {
            this.systemPrompt = prompts.get(PromptLibrary.POLICY_SYSTEM)
                    .getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public PolicyAnswer askAsCustomer(String question) {
        return ask(question, advisors.forCustomers());
    }

    public PolicyAnswer askAsStaff(String question) {
        return ask(question, advisors.forStaff());
    }

    private PolicyAnswer ask(String question, Advisor retrieval) {
        ChatResponse response = chatClient.prompt()
                .system(systemPrompt)
                .user(question)
                .advisors(retrieval)
                .call()
                .chatResponse();
        List<Document> retrieved = response.getMetadata().getOrDefault(
                QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS, List.of());
        return new PolicyAnswer(response.getResult().getOutput().getText(),
                retrieved.stream().map(PolicyAssistant::source)
                        .distinct().toList());
    }

    private static String source(Document chunk) {
        return chunk.getMetadata().get("source") + ", page "
                + chunk.getMetadata().get("page_number");
    }
}
