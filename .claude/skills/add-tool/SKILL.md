---
name: add-tool
description: >-
  Add a new tool to the OpsPilot agent safely. Use when asked to give the
  agent a new ability, such as looking something up or doing something for
  a customer.
---

# Adding a tool to OpsPilot

Follow these steps in order. Stop and ask the developer if a step does not
fit.

1. **Decide: read or act.** Does the tool only look something up, or does
   it change something (a refund, a message, memory, a ticket)? Write the
   answer down before you write code.
2. **Write the tool** in `opspilot-tools` (or the module that owns the
   data) as a `@Tool` method on a `@Component`, like `OrderTools`:
   - a short `name`, and a `description` that says when to use it, in the
     customer's words;
   - the customer comes from `OrderTools.customerId(context)`, never from
     a parameter;
   - check that the record belongs to that customer, as
     `findOrderOfCustomer` does.
3. **Register it** in the `tools` array of `ConversationService`.
4. **Classify it:** add the name to `ConversationService.READ_ONLY_TOOLS`
   or `ACTING_TOOLS`. If it moves money or cannot be undone, also add it to
   `ConfirmingAgentService.NEEDS_CONFIRMATION`.
5. **Test it:**
   - a unit test of the tool method, including another customer's ID,
     which must fail;
   - a `FakeClaude` test in which the model calls the tool and the answer
     uses the result;
   - run `ToolRulesTest` and `RolloutTest`: the inventory must list the
     tool, with `acts` set right.
6. **Report** what you changed, which tests you ran, and their result. Say
   which step you were unsure about.
