package com.rajkumarpanda.agents;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/** Chapter 16: Kartly's warehouse stock agent, served over A2A. */
@SpringBootApplication
@ConfigurationPropertiesScan
public class OpsPilotStockAgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpsPilotStockAgentApplication.class, args);
    }
}
