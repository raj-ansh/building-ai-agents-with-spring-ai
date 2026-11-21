package com.rajkumarpanda.agents.chat.inbox;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/**
 * Checks a draft before it is sent. The checks do not depend on each
 * other, so the model checks run at the same time (parallelization).
 */
@Component
class ReplyChecks {

    private static final Pattern ORDER_ID = Pattern.compile("KRT-\\d+");

    private final ChatClient promiseCheck;
    private final ChatClient factCheck;
    private final InboxProperties props;
    // Virtual threads: cheap to create, fine for waiting on HTTP calls.
    private final ExecutorService executor =
            Executors.newVirtualThreadPerTaskExecutor();

    ReplyChecks(ChatClient chatClient, ResourceLoader resources,
            InboxProperties props) {
        this.promiseCheck = checker(chatClient, resources, "check-promises",
                props);
        this.factCheck = checker(chatClient, resources, "check-facts", props);
        this.props = props;
    }

    /** Returns the problems found; an empty list means "send it". */
    List<String> check(String reply, String facts, String orderId,
            StepLog log) {
        List<String> problems = new ArrayList<>();
        // A check in plain code: no model needed to compare order IDs.
        Matcher ids = ORDER_ID.matcher(reply);
        while (ids.find()) {
            if (!ids.group().equals(orderId)) {
                problems.add("mentions another order: " + ids.group());
            }
        }
        // Voting: ask the same question several times, at once.
        List<Future<String>> votes = IntStream
                .rangeClosed(1, props.promiseVotes())
                .mapToObj(i -> executor.submit(() -> ask(promiseCheck,
                        "promise vote " + i,
                        "<reply>\n" + reply + "\n</reply>", log)))
                .toList();
        // Sectioning: a different check runs alongside the votes.
        Future<String> factVerdict = executor.submit(() -> ask(factCheck,
                "fact check", "<facts>\n" + facts + "\n</facts>\n<reply>\n"
                        + reply + "\n</reply>", log));

        Instant deadline = Instant.now().plus(props.checkTimeout());
        long promises = votes.stream()
                .map(vote -> await(vote, deadline))
                .filter(v -> !v.startsWith("NONE"))
                .count();
        if (promises * 2 > votes.size()) {
            problems.add("%d of %d votes: the reply may promise something"
                    .formatted(promises, votes.size()));
        }
        String verdict = await(factVerdict, deadline);
        if (!verdict.startsWith("SUPPORTED")) {
            problems.add("fact check: " + verdict);
        }
        return problems;
    }

    private static String ask(ChatClient checker, String step, String text,
            StepLog log) {
        String answer = log.model(step,
                () -> checker.prompt().user(text).call().chatResponse(),
                Function.identity()).getResult().getOutput().getText();
        return answer == null ? "" : answer.strip()
                .toUpperCase(Locale.ROOT);
    }

    /** A check that fails or runs out of time counts as failed. */
    private static String await(Future<String> check, Instant deadline) {
        long wait = Math.max(0,
                deadline.toEpochMilli() - System.currentTimeMillis());
        try {
            return check.get(wait, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            check.cancel(true);
            return "TIMEOUT";
        } catch (ExecutionException e) {
            return "ERROR " + e.getCause().getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "INTERRUPTED";
        }
    }

    private static ChatClient checker(ChatClient chatClient,
            ResourceLoader resources, String prompt, InboxProperties props) {
        return chatClient.mutate()
                .defaultSystem(resources.getResource(
                        "classpath:prompts/inbox/" + prompt + ".st"))
                .defaultOptions(
                        InboxProperties.options(props.checkModel(), 60))
                .build();
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }
}
