package com.rajkumarpanda.agents.chat;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
}
