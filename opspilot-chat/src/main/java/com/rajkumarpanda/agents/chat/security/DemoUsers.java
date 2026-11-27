package com.rajkumarpanda.agents.chat.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The demo sign-ins; the password comes from the environment only. */
@ConfigurationProperties("opspilot.security.demo")
public record DemoUsers(String password, List<String> customers,
        String staff, String admin) {

    public DemoUsers {
        customers = customers == null ? List.of() : customers;
    }
}
