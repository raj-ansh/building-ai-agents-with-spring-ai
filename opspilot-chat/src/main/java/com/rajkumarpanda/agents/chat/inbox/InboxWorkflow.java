package com.rajkumarpanda.agents.chat.inbox;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.chat.AskService;
import com.rajkumarpanda.agents.chat.IntentClassifier.Intent;
import com.rajkumarpanda.agents.chat.PolicyAnswer;
import com.rajkumarpanda.agents.chat.PolicyAssistant;
import com.rajkumarpanda.agents.chat.inbox.InboxResult.Route;
import com.rajkumarpanda.agents.core.OrderService;
import com.rajkumarpanda.agents.core.OrderSummary;

/**
 * Kartly's support inbox as a workflow: the path is fixed in this
 * class, and the model fills in four kinds of step: route, look up
 * policy, draft, check. No step lets the model choose what comes next.
 */
@Service
public class InboxWorkflow {

    /** Kartly order IDs have a fixed shape, so code can find them. */
    static final Pattern ORDER_ID = Pattern.compile("\\bKRT-?(\\d{5})\\b",
            Pattern.CASE_INSENSITIVE);

    static final String ASK_FOR_ORDER_ID = """
            Thank you for your message. Please reply with your order ID \
            (it starts with KRT-), and we will look into it right away.""";

    private final InboxRouter router;
    private final OrderService orders;
    private final PolicyAssistant policy;
    private final ReplyDrafter drafter;
    private final ReplyChecks checks;
    private final ReplyReviser reviser;
    private final InboxProperties props;

    public InboxWorkflow(InboxRouter router, OrderService orders,
            PolicyAssistant policy, ReplyDrafter drafter, ReplyChecks checks,
            ReplyReviser reviser, InboxProperties props) {
        this.router = router;
        this.orders = orders;
        this.policy = policy;
        this.drafter = drafter;
        this.checks = checks;
        this.reviser = reviser;
        this.props = props;
    }

    public InboxResult handle(Long customerId, String message) {
        StepLog log = new StepLog();
        // 1. Route (model): what does the customer want?
        Intent intent = router.route(message, log);
        // 2. Gate (code): only orders we can look up get an automatic reply.
        return switch (intent) {
            case DELIVERY, REFUND -> withOrder(customerId, message, intent,
                    log);
            case PRODUCT, OTHER -> result(Route.STAFF, null,
                    List.of("intent " + intent), intent, log);
        };
    }

    private InboxResult withOrder(Long customerId, String message,
            Intent intent, StepLog log) {
        // The order ID comes from the message text, not from the model:
        // a small model invented IDs for messages that had none.
        Optional<String> orderId = orderIdIn(message);
        if (orderId.isEmpty()) {
            return result(Route.ASK_FOR_ORDER_ID, ASK_FOR_ORDER_ID,
                    List.of(), intent, log);
        }
        Optional<OrderSummary> order = log.timed("look up order",
                () -> orders.findOrderOfCustomer(orderId.get(), customerId));
        if (order.isEmpty()) {
            // Not this customer's order, or no such order: a person looks.
            return result(Route.STAFF, null, List.of("order "
                    + orderId.get() + " not found for this customer"),
                    intent, log);
        }
        // 3. Facts (code, plus a policy lookup for refunds).
        String facts = AskService.describe(order.get());
        if (intent == Intent.REFUND) {
            PolicyAnswer rules = log.timed("policy lookup",
                    () -> policy.askAsStaff("What does the policy say "
                            + "about returning " + order.get().item() + "?"));
            facts += "\nReturn policy: " + rules.answer();
        }
        // 4. Draft (model), from those facts only.
        String draft = drafter.draft(facts, message, log);
        // 5. Check (code and models, in parallel), then decide.
        List<String> problems = checks.check(draft, facts,
                order.get().orderId(), log);
        // 6. Evaluator-optimizer (Chapter 14): the checks evaluate, the
        // reviser rewrites, the checks run again. Limits end the loop.
        for (int round = 1; round <= props.reviseRounds()
                && fixable(problems)
                && log.totalTokens() < props.tokenBudget(); round++) {
            String revised = reviser.revise(draft, problems, facts,
                    message, round, log);
            if (revised.isBlank() || revised.equals(draft)) {
                break; // no progress: a person takes over
            }
            draft = revised;
            problems = checks.check(draft, facts, order.get().orderId(),
                    log);
        }
        return problems.isEmpty()
                ? result(Route.SEND_REPLY, draft, problems, intent, log)
                : result(Route.STAFF, draft, problems, intent, log);
    }

    /** A rewrite cannot fix a check that timed out or failed. */
    static boolean fixable(List<String> problems) {
        return !problems.isEmpty() && problems.stream().noneMatch(p ->
                p.contains("TIMEOUT") || p.contains("ERROR")
                        || p.contains("INTERRUPTED"));
    }

    static Optional<String> orderIdIn(String message) {
        Matcher m = ORDER_ID.matcher(message);
        return m.find() ? Optional.of("KRT-" + m.group(1))
                : Optional.empty();
    }

    private static InboxResult result(Route route, String reply,
            List<String> reasons, Intent intent, StepLog log) {
        return new InboxResult(route, reply, reasons, intent, log.steps());
    }
}
