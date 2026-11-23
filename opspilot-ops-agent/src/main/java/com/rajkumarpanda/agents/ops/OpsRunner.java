package com.rajkumarpanda.agents.ops;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Runs one task from the command line:
 * java -jar opspilot-ops-agent.jar --task="Make the refund report"
 */
@Component
@ConditionalOnProperty(name = "task")
class OpsRunner implements ApplicationRunner {

    private final OpsAgent agent;

    OpsRunner(OpsAgent agent) {
        this.agent = agent;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> task = args.getOptionValues("task");
        OpsAgent.Result result = agent.run(String.join(" ", task));
        System.out.println("Workspace: " + result.workspace().root());
        result.toolCalls().forEach(call -> System.out.printf(
                "  %-6s %s%n", call.tool(),
                AuditLog.shorten(call.input(), 90)));
        if (result.limitReached()) {
            System.out.println("Stopped: the tool-call limit was reached.");
        }
        System.out.println("Answer: " + result.answer());
    }
}
