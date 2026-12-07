package com.rajkumarpanda.agents.chat.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rajkumarpanda.agents.chat.security.CustomerDirectory;
import com.rajkumarpanda.agents.chat.security.SecurityConfig;
import com.rajkumarpanda.agents.chat.security.SignedIn;
import org.springframework.test.web.servlet.MvcResult;

import reactor.core.publisher.Flux;

/** The chat API's HTTP layer: SSE format, history and errors. */
@WebMvcTest(ChatApiController.class)
@Import(SecurityConfig.class)
class ChatApiControllerTest {

    static final String ID = "1b4e28ba-2fa1-11d2-883f-0016d3cca427";

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CustomerDirectory customers;

    @BeforeEach
    void signIn() {
        SignedIn.knowTheCustomers(customers);
    }

    @MockitoBean
    ChatStreamService streams;

    @MockitoBean
    ChatMemory memory;

    @Test
    void streamsNamedEventsWithJsonData() throws Exception {
        when(streams.stream(1L, ID, "Hi")).thenReturn(Flux.just(
                ChatEvent.tool("findOrder"), ChatEvent.token(" Hello"),
                ChatEvent.done("stop")));

        MvcResult started = mvc.perform(post("/api/chat/conversations/"
                        + ID + "/stream")
                .with(SignedIn.customer(1))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Hi\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        String body = mvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // A client drops one space after "data:", as the SSE standard says.
        assertThat(body.replaceAll("(?m)^data: ", "data:")).isEqualTo("""
                        event:tool
                        data:{"type":"tool","text":"findOrder"}

                        event:token
                        data:{"type":"token","text":" Hello"}

                        event:done
                        data:{"type":"done","text":"stop"}

                        """);
    }

    @Test
    void aSecondReplyAtOnceIsAProblemDetail() throws Exception {
        when(streams.stream(anyLong(), anyString(), anyString()))
                .thenThrow(new ChatApiErrors.Busy());

        mvc.perform(post("/api/chat/conversations/" + ID + "/stream")
                .with(SignedIn.customer(1))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Hi\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentType(
                        MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Reply in progress"));
    }

    @Test
    void aBadConversationIdIsRejected() throws Exception {
        mvc.perform(post("/api/chat/conversations/x:customer-2:0/stream")
                .with(SignedIn.customer(1))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Hi\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "Bad conversation ID"));
    }

    @Test
    void stopIsAnExplicitRequest() throws Exception {
        mvc.perform(delete("/api/chat/conversations/" + ID + "/stream")
                .with(SignedIn.customer(1)))
                .andExpect(status().isNoContent());

        verify(streams).stop(1L);
    }

    @Test
    void historyShowsOnlyTheCustomerAndTheAssistant() throws Exception {
        when(memory.get(eq("customer-1:" + ID))).thenReturn(List.of(
                new SystemMessage("You are OpsPilot."),
                new UserMessage("Has my lamp arrived?"),
                new AssistantMessage("Yes, on November 3.")));

        mvc.perform(get("/api/chat/conversations/" + ID + "/messages")
                .with(SignedIn.customer(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].role").value("customer"))
                .andExpect(jsonPath("$[1].text").value(
                        "Yes, on November 3."));
    }
}
