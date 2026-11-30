package com.rajkumarpanda.agents.chat.observe;

import org.springframework.ai.tool.execution.DefaultToolExecutionExceptionProcessor;
import org.springframework.ai.tool.execution.ToolExecutionExceptionProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.rajkumarpanda.agents.chat.PromptProperties;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;

/** Spring Boot registers the filter and the handler by their types. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ ModelPrices.class, BudgetProperties.class })
class ObserveConfig {

    @Bean
    CallTags callTags(PromptProperties prompts) {
        return new CallTags(prompts.version());
    }

    @Bean
    CostMeter costMeter(MeterRegistry meters, ModelPrices prices) {
        return new CostMeter(meters, prices);
    }

    /**
     * Spring AI turns a tool's exception into text for the model, so the
     * tool's span and metric would say "no error". This marks them first.
     */
    @Bean
    ToolExecutionExceptionProcessor toolErrors(ObservationRegistry registry) {
        ToolExecutionExceptionProcessor standard =
                DefaultToolExecutionExceptionProcessor.builder().build();
        return exception -> {
            Observation toolCall = registry.getCurrentObservation();
            if (toolCall != null) {
                toolCall.error(exception.getCause() == null
                        ? exception : exception.getCause());
            }
            return standard.process(exception);
        };
    }

    @Bean
    TokenBudget tokenBudget(JdbcClient jdbc, BudgetProperties props) {
        return new TokenBudget(jdbc, props);
    }
}
