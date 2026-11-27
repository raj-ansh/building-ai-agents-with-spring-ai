package com.rajkumarpanda.agents.chat.security;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Finds the customer behind a login name, which is the customer's email. */
@Component
public class CustomerDirectory {

    private final JdbcClient jdbc;

    public CustomerDirectory(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Long> customerIdFor(String email) {
        return jdbc.sql("SELECT id FROM customer WHERE email = ?")
                .param(email)
                .query(Long.class)
                .optional();
    }
}
