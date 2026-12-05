package com.rajkumarpanda.agents.chat.security;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.util.Map;
import java.util.Optional;

import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Signed-in users for MockMvc tests, with the CSRF token a browser sends. */
public final class SignedIn {

    static final Map<Long, String> EMAILS = Map.of(
            1L, "asha.rao@example.com",
            2L, "daniel.ortiz@example.com",
            3L, "mei.lin@example.com");

    private SignedIn() {
    }

    /** The seeded customer with this ID, signed in. */
    public static RequestPostProcessor customer(long id) {
        return request -> csrf().postProcessRequest(user(EMAILS.get(id))
                .roles("CUSTOMER").postProcessRequest(request));
    }

    /** A staff member: signed in, but not a customer. */
    public static RequestPostProcessor staff() {
        return request -> csrf().postProcessRequest(
                user("staff@kartly.example").roles("STAFF")
                        .postProcessRequest(request));
    }

    /** An administrator (Chapter 23: the agent inventory). */
    public static RequestPostProcessor admin() {
        return request -> csrf().postProcessRequest(
                user("admin@kartly.example").roles("ADMIN")
                        .postProcessRequest(request));
    }

    /** Teaches a mocked directory the seeded customers. */
    public static void knowTheCustomers(CustomerDirectory directory) {
        EMAILS.forEach((id, email) ->
                when(directory.customerIdFor(email))
                        .thenReturn(Optional.of(id)));
    }
}
