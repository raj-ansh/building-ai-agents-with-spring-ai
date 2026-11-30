package com.rajkumarpanda.agents.chat.inbox;

import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.chat.observe.CallTags;

/**
 * The optimizer of an evaluator-optimizer loop: rewrites a draft with
 * the problems that the checks (the evaluator) found.
 */
@Component
class ReplyReviser {

    private static final Pattern INPUT_TAGS =
            Pattern.compile("</?(facts|message|reply|problems)>");

    private final ChatClient chatClient;

    ReplyReviser(ChatClient chatClient, ResourceLoader resources,
            InboxProperties props) {
        this.chatClient = chatClient.mutate()
                .defaultAdvisors(a -> a.param(CallTags.FEATURE,
                        "inbox-revise"))
                .defaultSystem(resources.getResource(
                        "classpath:prompts/inbox/revise.st"))
                .defaultOptions(
                        InboxProperties.options(props.draftModel(), 300))
                .build();
    }

    String revise(String draft, List<String> problems, String facts,
            String message, int round, StepLog log) {
        String input = "<facts>\n" + facts + "\n</facts>\n<message>\n"
                + message + "\n</message>\n<reply>\n" + draft
                + "\n</reply>\n<problems>\n- " + String.join("\n- ", problems)
                + "\n</problems>";
        String revised = log.model("revise " + round,
                () -> chatClient.prompt().user(input).call().chatResponse(),
                Function.identity()).getResult().getOutput().getText();
        // A rewrite that echoes the input tags is not a reply. Returning ""
        // ends the loop: llama3.2:3b once copied <facts> into its answer.
        return revised == null || INPUT_TAGS.matcher(revised).find()
                ? "" : revised.strip();
    }
}
