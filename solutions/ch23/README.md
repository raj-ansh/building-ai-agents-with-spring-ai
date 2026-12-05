# Chapter 23 solutions

Exercises 1 and 2 were tested on 2026-12-05 in a copy of the code at `ch23-end`: `ForgetHandoversTest` 1/1,
`SummaryReadyTest` 2/2, and `ConversationControllerTest` 5/5 with the changed controller.

## 1. Forget the handovers too

`HandoverLog` gets a method that deletes a customer's rows:

```java
    /** Exercise 1: part of "forget me". */
    public void forget(Long customerId) {
        jdbc.sql("DELETE FROM handover WHERE customer_id = :customer")
                .param("customer", customerId)
                .update();
    }
```

`ConversationController` takes `HandoverLog` as a fourth constructor argument and calls it after
`forgetMe.forget(customerId)`:

```java
    @DeleteMapping("/me/memory")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void forgetMe(@CustomerId Long customerId) {
        forgetMe.forget(customerId);
        handovers.forget(customerId);
    }
```

`ConversationControllerTest` needs one more `@MockitoBean HandoverLog handovers;`. The test, in
`opspilot-chat/src/test/java/com/rajkumarpanda/agents/chat/rollout/ForgetHandoversTest.java`:

```java
@SpringBootTest(properties = { "spring.ai.model.embedding=none",
        "management.otlp.metrics.export.enabled=false",
        "management.tracing.export.enabled=false" })
@AutoConfigureMockMvc
@Import(PostgresTestContainer.class)
class ForgetHandoversTest {

    @MockitoBean
    EmbeddingModel embeddings;

    @Autowired
    HandoverLog handovers;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    MockMvc mvc;

    long count(long customerId) {
        return jdbc.sql("SELECT count(*) FROM handover WHERE customer_id = ?")
                .param(customerId).query(Long.class).single();
    }

    @Test
    void forgetMeDeletesTheCallersHandoversOnly() throws Exception {
        handovers.open(1L, "Where is my lamp?");
        handovers.open(2L, "Where is my dinner set?");

        mvc.perform(delete("/api/me/memory").with(SignedIn.customer(1)))
                .andExpect(status().isNoContent());

        assertThat(count(1)).isZero();
        assertThat(count(2)).isEqualTo(1);
    }
}
```

A shared service would be cleaner than two calls in a controller once a third store appears: one `forget` that every
module that keeps customer data registers with.

## 2. The gate as code

Whole percentages keep the comparison in integer arithmetic, so the edge cases are exact and easy to test.

```java
    public record Summary(long reviewed, long fitToSend) {

        /** Exercise 2: enough reviews, and a big enough share fit to send. */
        public boolean ready(int minReviewed, int minPercent) {
            return reviewed >= minReviewed
                    && fitToSend * 100 >= (long) minPercent * reviewed;
        }
    }
```

```java
class SummaryReadyTest {

    @Test
    void tooFewReviewsAreNeverEnough() {
        assertThat(new Summary(199, 199).ready(200, 95)).isFalse();
        assertThat(new Summary(200, 190).ready(200, 95)).isTrue();
    }

    @Test
    void theShareCountsExactly() {
        assertThat(new Summary(1000, 949).ready(200, 95)).isFalse();
        assertThat(new Summary(1000, 950).ready(200, 95)).isTrue();
    }
}
```

## 3. Your register entry

No single answer. For OpsPilot as built in this book, the questions with evidence but often without an owner are
"Who can turn it off, and how fast?" (the live share is configuration: who may change it at night?) and "What data
does it see, and for how long?" (memory, the handover table, traces and the audit log each keep customer text, with
different retention). Name a person for each before the canary starts.
