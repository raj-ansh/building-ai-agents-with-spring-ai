package com.rajkumarpanda.agents;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Kartly's order system as an MCP server. In the root package, so Spring
 * finds the services, entities and repositories of opspilot-core.
 */
@SpringBootApplication
public class OpsPilotMcpServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpsPilotMcpServerApplication.class, args);
    }
}
