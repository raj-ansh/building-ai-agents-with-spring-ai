package com.rajkumarpanda.agents;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Chapter 15: an operations agent with skills, files and a sandbox. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class OpsPilotOpsAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpsPilotOpsAgentApplication.class, args);
    }
}
