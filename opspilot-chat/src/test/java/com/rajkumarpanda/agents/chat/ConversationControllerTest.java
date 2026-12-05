package com.rajkumarpanda.agents.chat;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.resilience.InvocationRejectedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rajkumarpanda.agents.chat.rollout.RolloutService;
import com.rajkumarpanda.agents.chat.security.CustomerDirectory;
import com.rajkumarpanda.agents.chat.security.SecurityConfig;
import com.rajkumarpanda.agents.chat.security.SignedIn;
import com.rajkumarpanda.agents.memory.CustomerPreferences;
import com.rajkumarpanda.agents.memory.ForgetMeService;

@WebMvcTest(ConversationController.class)
@Import(SecurityConfig.class)
class ConversationControllerTest {

    static final String ID = "3f2b6c1e-8a4d-4f0e-9b7a-2c5d1e6f7a80";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CustomerDirectory customers;

    @BeforeEach
    void signIn() {
        SignedIn.knowTheCustomers(customers);
    }

    @MockitoBean
    RolloutService conversations;

    @MockitoBean
    CustomerPreferences preferences;

    @MockitoBean
    ForgetMeService forgetMe;

    @Test
    void startsAConversationWithANewId() throws Exception {
        mvc.perform(post("/api/conversations").with(SignedIn.customer(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").isString());
    }

    @Test
    void sendsAMessageForTheCustomerInTheHeader() throws Exception {
        when(conversations.send(1L, ID, "Hello")).thenReturn(
                new AgentResponse("Hi.", "stub", 50, 5));

        mvc.perform(post("/api/conversations/" + ID + "/messages")
                .with(SignedIn.customer(1))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"message": "Hello"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Hi."));
    }

    /** Chapter 21: a full agent says so, with a time to try again. */
    @Test
    void aBusyAgentIsServiceUnavailable() throws Exception {
        when(conversations.send(1L, ID, "Hello")).thenThrow(
                new InvocationRejectedException("Limit reached", this));

        mvc.perform(post("/api/conversations/" + ID + "/messages")
                .with(SignedIn.customer(1))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"message": "Hello"}
                        """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "5"))
                .andExpect(jsonPath("$.title")
                        .value("The assistant is busy"));
    }

    @Test
    void aBadConversationIdIsABadRequest() throws Exception {
        when(conversations.send(1L, "nope", "Hello")).thenThrow(
                new IllegalArgumentException("Bad conversation ID"));

        mvc.perform(post("/api/conversations/nope/messages")
                .with(SignedIn.customer(1))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"message": "Hello"}
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void forgetsTheCallerOnly() throws Exception {
        mvc.perform(delete("/api/me/memory").with(SignedIn.customer(3)))
                .andExpect(status().isNoContent());

        verify(forgetMe).forget(3L);
    }
}
