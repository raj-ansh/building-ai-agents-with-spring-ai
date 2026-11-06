package com.rajkumarpanda.agents;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Lives in the root package, so Spring finds the beans, entities and
 * repositories of opspilot-core (com.rajkumarpanda.agents.core) too.
 */
@SpringBootApplication
public class OpsPilotChatApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpsPilotChatApplication.class, args);
    }
}
