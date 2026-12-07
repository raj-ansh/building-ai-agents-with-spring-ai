package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.rajkumarpanda.agents.chat.security.CustomerDirectory;
import com.rajkumarpanda.agents.chat.security.SecurityConfig;
import com.rajkumarpanda.agents.chat.security.SignedIn;

import reactor.core.publisher.Flux;

/** The HTTP layer only: real JSON in, real JSON out, services mocked. */
@WebMvcTest(AskController.class)
@Import(SecurityConfig.class)
class AskControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CustomerDirectory customers;

    @MockitoBean
    AskService askService;

    @MockitoBean
    IntentClassifier intentClassifier;

    @MockitoBean
    TriageService triageService;

    @Test
    void acceptsARequestWithoutTheOptionalFields() throws Exception {
        when(askService.ask(any())).thenReturn(new AskResponse(
                "Hello from OpsPilot.", "stub", 10, 5, "v1"));

        mvc.perform(post("/api/ask").with(SignedIn.customer(1))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"question": "Hi"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Hello from OpsPilot."))
                .andExpect(jsonPath("$.inputTokens").value(10))
                .andExpect(jsonPath("$.promptVersion").value("v1"));
    }

    @Test
    void classifiesAMessage() throws Exception {
        when(intentClassifier.classify("Where is my parcel?"))
                .thenReturn(IntentClassifier.Intent.DELIVERY);

        mvc.perform(post("/api/intent").with(SignedIn.customer(1))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"message": "Where is my parcel?"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("DELIVERY"));
    }

    @Test
    void streamsJsonChunksAndADoneEvent() throws Exception {
        when(askService.stream(any())).thenReturn(Flux.just("Hello", " world"));

        MvcResult started = mvc.perform(get("/api/ask/stream").with(SignedIn.customer(1))
                .param("question", "Hi"))
                .andExpect(request().asyncStarted())
                .andReturn();
        String body = mvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        // The leading space of " world" survives inside the JSON. A client
        // drops one space after "data:", as the SSE standard says.
        assertThat(body.replaceAll("(?m)^data: ", "data:")).contains(
                "data:{\"text\":\"Hello\"}",
                "data:{\"text\":\" world\"}",
                "event:done");
    }
}
