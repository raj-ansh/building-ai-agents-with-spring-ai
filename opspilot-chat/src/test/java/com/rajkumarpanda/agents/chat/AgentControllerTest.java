package com.rajkumarpanda.agents.chat;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AgentController.class)
class AgentControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AgentService agentService;

    @MockitoBean
    ConfirmingAgentService confirmingAgent;

    @Test
    void passesTheCustomerFromTheHeader() throws Exception {
        when(agentService.handle(1L, "Where is my lamp?")).thenReturn(
                new AgentResponse("It was delivered.", "stub", 50, 5));

        mvc.perform(post("/api/agent")
                .header("X-Customer-Id", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"message": "Where is my lamp?"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("It was delivered."));
    }

    @Test
    void rejectsRequestsWithoutACustomer() throws Exception {
        mvc.perform(post("/api/agent")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"message": "Where is my lamp?"}
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void confirmsAPendingCallById() throws Exception {
        UUID id = UUID.randomUUID();
        when(confirmingAgent.confirm(1L, id)).thenReturn(
                new ConfirmingResponse("Waiting for staff review",
                        List.of("requestRefund"), false, null));

        mvc.perform(post("/api/agent/confirming/" + id)
                .header("X-Customer-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.needsConfirmation").value(false));
    }

    @Test
    void nothingToConfirmIsABadRequest() throws Exception {
        UUID id = UUID.randomUUID();
        when(confirmingAgent.confirm(2L, id)).thenThrow(
                new IllegalArgumentException("Nothing to confirm"));

        mvc.perform(post("/api/agent/confirming/" + id)
                .header("X-Customer-Id", "2"))
                .andExpect(status().isBadRequest());
    }
}
