package com.rajkumarpanda.agents.chat.brief;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.chat.brief.BriefTask.Kind;
import com.rajkumarpanda.agents.chat.brief.CaseBrief.TaskResult;
import com.rajkumarpanda.agents.chat.inbox.StepLog;
import com.rajkumarpanda.agents.core.OrderService;

import jakarta.annotation.PreDestroy;

/**
 * Orchestrator-workers: a model plans which lookups a case brief needs,
 * code checks the plan, workers run the tasks in parallel, and a model
 * writes the brief from their results.
 */
@Service
public class CaseBriefService {

    static final int MAX_TASKS = 6;
    private static final Pattern ORDER_ID = Pattern.compile("KRT-\\d{5}");

    private final ChatClient planner;
    private final ChatClient writer;
    private final BriefWorkers workers;
    private final OrderService orders;
    private final Duration workerTimeout;
    private final ExecutorService executor =
            Executors.newVirtualThreadPerTaskExecutor();

    CaseBriefService(ChatClient chatClient, ResourceLoader resources,
            BriefWorkers workers, OrderService orders,
            @Value("${opspilot.brief.worker-timeout:120s}")
            Duration workerTimeout) {
        this.planner = chatClient.mutate()
                .defaultSystem(resources.getResource(
                        "classpath:prompts/brief/plan.st"))
                .defaultOptions(ChatOptions.builder().maxTokens(500))
                .build();
        this.writer = chatClient.mutate()
                .defaultSystem(resources.getResource(
                        "classpath:prompts/brief/write.st"))
                .defaultOptions(ChatOptions.builder().maxTokens(400))
                .build();
        this.workers = workers;
        this.orders = orders;
        this.workerTimeout = workerTimeout;
    }

    public CaseBrief brief(Long customerId, String request) {
        StepLog log = new StepLog();
        // 1. Orchestrator (model): which lookups does this request need?
        BriefPlan plan = log.model("plan", () -> planner.prompt()
                        .user("<request>\n" + request + "\n</request>")
                        .call()
                        .responseEntity(BriefPlan.class, spec -> spec
                                .useProviderStructuredOutput()
                                .validateSchema()),
                ResponseEntity::response).entity();
        // 2. Check the plan (code): the model proposes, code decides.
        List<String> rejected = new ArrayList<>();
        List<BriefTask> tasks = backstops(
                accept(plan, customerId, request, rejected), customerId,
                request, rejected);
        // 3. Workers, in parallel.
        List<TaskResult> results = runAll(tasks, customerId, log);
        // 4. Synthesizer (model): one brief from all results.
        String brief = log.model("write", () -> writer.prompt()
                        .user(writerInput(request, results, rejected))
                        .call()
                        .chatResponse(),
                Function.identity()).getResult().getOutput().getText();
        return new CaseBrief(brief, results, rejected, log.steps());
    }

    /** Keeps only tasks that are complete, new, allowed and few. */
    List<BriefTask> accept(BriefPlan plan, Long customerId, String request,
            List<String> rejected) {
        List<BriefTask> accepted = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String upperRequest = request.toUpperCase(Locale.ROOT);
        for (BriefTask task : plan == null || plan.tasks() == null
                ? List.<BriefTask>of() : plan.tasks()) {
            String problem = problem(task, customerId, upperRequest);
            if (problem == null && accepted.size() == MAX_TASKS) {
                problem = "more than " + MAX_TASKS + " tasks";
            }
            if (problem == null && !seen.add(key(normalised(task)))) {
                problem = "asked twice";
            }
            if (problem == null) {
                accepted.add(normalised(task));
            } else {
                rejected.add(describe(task) + ": " + problem);
            }
        }
        return accepted;
    }

    /**
     * What a plan must not miss, added by code: every order ID written in
     * the request, and the customer's orders if nothing else is left.
     */
    List<BriefTask> backstops(List<BriefTask> accepted, Long customerId,
            String request, List<String> rejected) {
        List<BriefTask> tasks = new ArrayList<>(accepted);
        Matcher ids = ORDER_ID.matcher(request.toUpperCase(Locale.ROOT));
        while (ids.find() && tasks.size() < MAX_TASKS) {
            String id = ids.group();
            boolean planned = tasks.stream().anyMatch(t ->
                    t.kind() == Kind.ORDER && id.equals(t.orderId()));
            if (planned || rejected.stream().anyMatch(r -> r.contains(id))) {
                continue;
            }
            if (orders.findOrderOfCustomer(id, customerId).isPresent()) {
                tasks.add(new BriefTask(Kind.ORDER, id, null,
                        "named in the request"));
            } else {
                rejected.add("ORDER " + id + ": not this customer's order");
            }
        }
        if (tasks.isEmpty()) {
            tasks.add(new BriefTask(Kind.ORDERS_OF_CUSTOMER, null, null,
                    "nothing else was planned"));
        }
        return tasks;
    }

    private String problem(BriefTask task, Long customerId,
            String upperRequest) {
        if (task == null || task.kind() == null) {
            return "no task kind";
        }
        return switch (task.kind()) {
            case ORDER, PENDING_REFUNDS -> orderProblem(task.orderId(),
                    customerId, upperRequest);
            case POLICY -> task.question() == null
                    || task.question().isBlank() ? "no question" : null;
            case ORDERS_OF_CUSTOMER -> null;
        };
    }

    /** An order ID must be well formed, in the request, and the customer's. */
    private String orderProblem(String orderId, Long customerId,
            String upperRequest) {
        String id = orderId == null ? "" : orderId.trim()
                .toUpperCase(Locale.ROOT);
        if (!ORDER_ID.matcher(id).matches()) {
            return "no valid order ID";
        }
        if (!upperRequest.contains(id)) {
            return "order ID not in the request";
        }
        if (orders.findOrderOfCustomer(id, customerId).isEmpty()) {
            return "not this customer's order";
        }
        return null;
    }

    private List<TaskResult> runAll(List<BriefTask> tasks, Long customerId,
            StepLog log) {
        List<Future<String>> futures = tasks.stream()
                .map(task -> executor.submit(() -> log.timed(
                        "worker " + describe(task),
                        () -> workers.run(task, customerId))))
                .toList();
        List<TaskResult> results = new ArrayList<>();
        for (int i = 0; i < tasks.size(); i++) {
            results.add(new TaskResult(tasks.get(i), await(futures.get(i))));
        }
        return results;
    }

    private String await(Future<String> work) {
        try {
            return work.get(workerTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            work.cancel(true);
            return "FAILED: no result in time";
        } catch (ExecutionException e) {
            return "FAILED: " + e.getCause().getMessage();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "FAILED: interrupted";
        }
    }

    /** The results, and plainly what was not looked up. */
    private static String writerInput(String request,
            List<TaskResult> results, List<String> rejected) {
        StringBuilder found = new StringBuilder(results.stream()
                .map(r -> "[" + describe(r.task()) + "]\n" + r.result())
                .collect(Collectors.joining("\n\n")));
        if (results.stream().noneMatch(r -> r.task().kind() == Kind.POLICY)) {
            found.append("\n\n[POLICY]\nNo policy was looked up.");
        }
        for (String refused : rejected) {
            found.append("\n\n[NOT LOOKED UP]\n").append(refused);
        }
        return "<request>\n" + request + "\n</request>\n<results>\n"
                + found + "\n</results>";
    }

    private static BriefTask normalised(BriefTask task) {
        String id = task.orderId() == null ? null
                : task.orderId().trim().toUpperCase(Locale.ROOT);
        return switch (task.kind()) {
            case ORDER, PENDING_REFUNDS ->
                    new BriefTask(task.kind(), id, null, task.reason());
            case POLICY -> new BriefTask(Kind.POLICY, null,
                    task.question().trim(), task.reason());
            case ORDERS_OF_CUSTOMER -> new BriefTask(Kind.ORDERS_OF_CUSTOMER,
                    null, null, task.reason());
        };
    }

    private static String key(BriefTask task) {
        return task.kind() + "|" + task.orderId() + "|" + task.question();
    }

    static String describe(BriefTask task) {
        if (task == null || task.kind() == null) {
            return "?";
        }
        return switch (task.kind()) {
            case ORDER, PENDING_REFUNDS -> task.kind() + " " + task.orderId();
            case POLICY -> "POLICY \"" + task.question() + "\"";
            case ORDERS_OF_CUSTOMER -> "ORDERS_OF_CUSTOMER";
        };
    }

    @PreDestroy
    void stop() {
        executor.shutdownNow();
    }
}
