package com.rajkumarpanda.agents.chat;

import static org.mockito.ArgumentMatchers.any;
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

/** The HTTP layer only: real JSON in, real JSON out, AskService mocked. */
@WebMvcTest(AskController.class)
class AskControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AskService askService;

    @Test
    void acceptsARequestWithoutTheOptionalFields() throws Exception {
        when(askService.ask(any())).thenReturn(
                new AskResponse("Hello from OpsPilot.", "stub", 10, 5));

        mvc.perform(post("/api/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"question": "Hi"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Hello from OpsPilot."))
                .andExpect(jsonPath("$.inputTokens").value(10));
    }
}
