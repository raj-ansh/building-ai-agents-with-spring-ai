package com.rajkumarpanda.agents.desk;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** The terminal loop: one question per line, "exit" to stop. */
@Component
@ConditionalOnProperty(name = "opspilot.desk.interactive",
        havingValue = "true", matchIfMissing = true)
class StaffDesk implements ApplicationRunner {

    private final DeskAgent agent;
    private final StaffConsole console;

    StaffDesk(DeskAgent agent, StaffConsole console) {
        this.agent = agent;
        this.console = console;
    }

    @Override
    public void run(ApplicationArguments args) {
        console.show("OpsPilot staff desk. Type a question, or exit.");
        while (true) {
            String question = console.ask("staff>");
            if (question == null
                    || question.trim().equalsIgnoreCase("exit")) {
                return;
            }
            if (question.isBlank()) {
                continue;
            }
            try {
                console.show(agent.ask(question));
            } catch (RuntimeException e) {
                console.show("Sorry, that failed: " + e.getMessage());
            }
        }
    }
}
