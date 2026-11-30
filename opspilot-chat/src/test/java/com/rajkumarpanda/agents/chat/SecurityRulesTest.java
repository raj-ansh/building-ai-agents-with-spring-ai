package com.rajkumarpanda.agents.chat;

import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.rajkumarpanda.agents.chat.security.CustomerDirectory;
import com.rajkumarpanda.agents.chat.security.SecurityConfig;
import com.rajkumarpanda.agents.chat.security.SignedIn;
import com.rajkumarpanda.agents.core.RefundService;
import com.rajkumarpanda.agents.knowledge.PolicyIngestion;

/** Who may call what, with the real rules and real demo sign-ins. */
@WebMvcTest(controllers = { AgentController.class, StaffController.class,
        PolicyController.class },
        properties = "opspilot.security.demo.password=test-only")
@Import(SecurityConfig.class)
class SecurityRulesTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CustomerDirectory customers;

    @MockitoBean
    AgentService agent;

    @MockitoBean
    ConfirmingAgentService confirming;

    @MockitoBean
    RefundService refunds;

    @MockitoBean
    PolicyAssistant policies;

    @MockitoBean
    PolicyIngestion ingestion;

    @BeforeEach
    void signIn() {
        SignedIn.knowTheCustomers(customers);
    }

    @Test
    void customersCannotUseStaffEndpoints() throws Exception {
        mvc.perform(post("/api/staff/refunds/7/approve")
                .with(SignedIn.customer(2)))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffApproveInTheirOwnName() throws Exception {
        mvc.perform(post("/api/staff/refunds/7/approve")
                .with(SignedIn.staff()))
                .andExpect(status().isOk());

        verify(refunds).approve(7L, "staff@kartly.example");
    }

    @Test
    void onlyAdminsMayReindexThePolicies() throws Exception {
        mvc.perform(post("/api/admin/policies/ingest")
                .with(SignedIn.staff()))
                .andExpect(status().isForbidden());
    }

    /** Chapter 20: metrics show what the business spends and on what. */
    @Test
    void actuatorEndpointsAreForAdmins() throws Exception {
        mvc.perform(get("/actuator/metrics").with(SignedIn.customer(2)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/actuator/metrics").with(SignedIn.staff()))
                .andExpect(status().isForbidden());
    }

    @Test
    void browsersAreSentToTheLoginPage() throws Exception {
        mvc.perform(get("/chat.html").accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void scriptsGetAnUnauthorizedStatusInstead() throws Exception {
        mvc.perform(get("/chat.html"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void scriptsWithBasicAuthNeedNoCsrfToken() throws Exception {
        mvc.perform(post("/api/agent")
                .with(httpBasic("asha.rao@example.com", "test-only"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\": \"Hi\"}"))
                .andExpect(status().isOk());

        verify(agent).handle(1L, "Hi");
    }

    @Test
    void aWrongPasswordIsUnauthorized() throws Exception {
        mvc.perform(post("/api/agent")
                .with(httpBasic("asha.rao@example.com", "guess"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\": \"Hi\"}"))
                .andExpect(status().isUnauthorized());
    }
}
