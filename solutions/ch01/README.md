# Chapter 1 — suggested answers

Chapter 1 has no code. These are suggested answers; other answers can be right if the reasoning holds.

## Exercise 1: Classify the design

| Task | Design | Why |
| --- | --- | --- |
| (a) "What are your opening hours?" | Chatbot (or no LLM at all) | One fixed fact. A single call with the hours in the system prompt is enough; a plain FAQ page is cheaper still. |
| (b) Tag every support email with one of five categories | Workflow | The steps never change: classify, then route. The model only does the classification step. |
| (c) "Which of this customer's orders are eligible for return?" | Agent (bounded) | The agent must find the customer's orders, check each against the return policy, and decide how many lookups it needs. All tools are read-only, so risk is low. |
| (d) Monthly sales report with fixed sections | Workflow | The sections and data queries are known in advance. Run the queries in code; use the model only to write the summary text. |
| (e) Change a delivery address, depending on shipping status | Agent (bounded), or a routed workflow | The path depends on what the lookup returns. Because changing the address modifies data, the change tool needs a rule check (not shipped yet) in code. If there are only two paths, a routed workflow is simpler. |

## Exercise 2: Trace a request

Customer: "Please cancel order KRT-20931 if it has not shipped yet."

1. **Your code** sends the system prompt, the customer message and the tools `findOrder`, `getShippingStatus`, `cancelOrder`.
2. **Model** requests `findOrder(orderId = "KRT-20931")`.
3. **Your code** checks that the order belongs to the signed-in customer (from the security context, not from the model), runs the lookup, and adds the result: status PAID, not yet handed to the courier.
4. **Model** requests `getShippingStatus(orderId = "KRT-20931")`.
5. **Your code** runs it and adds the result: no shipment created.
6. **Model** requests `cancelOrder(orderId = "KRT-20931")`.
7. **Your code** applies the rule check **here**, before acting. It confirms again that the order has not shipped and that the caller owns the order. The model's earlier reasoning is not proof: the status may have changed since step 5, and the request could have come from a prompt injection. Depending on Kartly's policy, the cancellation either runs (low-value, unshipped orders) or becomes a pending request for staff approval.
8. **Your code** adds the result: "cancelled" or "cancellation awaiting approval".
9. **Model** replies with a text answer confirming what happened.

Why there: `cancelOrder` is the only step that changes data and cannot easily be undone. Read-only steps (2–5) need ownership checks but no approval.

## Exercise 3: Apply the five questions

There is no single answer. A good answer:

- states plainly whether the steps can be drawn as a flowchart today;
- lists the tools and marks each one *read-only* or *changes data*;
- names at least one action that needs human approval, or explains why none does;
- describes a concrete way to check answers (for example, 30 real past requests with known correct outcomes);
- picks a position on the autonomy spectrum and explains why one step to the left would not be enough.
