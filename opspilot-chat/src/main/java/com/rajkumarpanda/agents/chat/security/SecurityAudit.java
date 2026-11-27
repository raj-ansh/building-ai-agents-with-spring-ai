package com.rajkumarpanda.agents.chat.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.authorization.event.AuthorizationDeniedEvent;
import org.springframework.stereotype.Component;

/**
 * Sign-ins, failed sign-ins and refused requests, in the same audit log
 * as the tool calls. Who tried what, and whether it was allowed.
 */
@Component
class SecurityAudit {

    private static final Logger AUDIT =
            LoggerFactory.getLogger("opspilot.audit");

    @EventListener
    void signedIn(AuthenticationSuccessEvent event) {
        AUDIT.info("event=sign-in user={}",
                event.getAuthentication().getName());
    }

    @EventListener
    void signInFailed(AbstractAuthenticationFailureEvent event) {
        AUDIT.warn("event=sign-in-failed user={} reason={}",
                event.getAuthentication().getName(),
                event.getException().getClass().getSimpleName());
    }

    @EventListener
    void denied(AuthorizationDeniedEvent<?> event) {
        AUDIT.warn("event=access-denied user={}",
                event.getAuthentication().get().getName());
    }
}
