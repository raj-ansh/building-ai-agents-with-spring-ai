# Chapter 22 solutions

All three run on your machine; none needs an AWS account.

## 1. Haiku for routing

The router already takes its model from `opspilot.inbox.router-model` (Chapter 13), and the `aws` profile already
has Haiku's price under its Bedrock ID. On ECS, add one environment variable to the task definition:

```json
{ "name": "OPSPILOT_ROUTER_MODEL", "value": "global.anthropic.claude-haiku-5-5" }
```

The test lives in the router's package, because `InboxRouter` is package-private. Put it in
`opspilot-chat/src/test/java/com/rajkumarpanda/agents/chat/inbox/HaikuRouterTest.java`:

```java
@SpringBootTest(properties = { "DB_HOST=unused", "DB_PASSWORD=unused",
        "opspilot.inbox.router-model=global.anthropic.claude-haiku-5-5",
        "management.otlp.metrics.export.enabled=false",
        "management.tracing.export.enabled=false" })
@ActiveProfiles("aws")
@Import({ PostgresTestContainer.class, HaikuRouterTest.FakeEndpoint.class })
class HaikuRouterTest {

    static final FakeBedrock bedrock = new FakeBedrock();

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeEndpoint {

        @Bean
        BedrockRuntimeClient bedrockRuntimeClient() {
            return BedrockRuntimeClient.builder()
                    .endpointOverride(URI.create(bedrock.url()))
                    .region(Region.US_EAST_1)
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create("test", "test")))
                    .httpClient(Apache5HttpClient.create())
                    .build();
        }
    }

    @AfterAll
    static void stop() {
        bedrock.close();
    }

    @Autowired
    InboxRouter router;

    @Autowired
    MeterRegistry meters;

    double sum(String meter) {
        return meters.find(meter).counters().stream()
                .mapToDouble(Counter::count).sum();
    }

    @Test
    void theRouterAsksHaikuAndKnowsItsPrice() {
        bedrock.text("DELIVERY", 300, 0, 0, 2);

        assertThat(router.route("Where is my lamp?", new StepLog()))
                .isEqualTo(Intent.DELIVERY);
        assertThat(bedrock.paths).containsExactly(
                "/model/global.anthropic.claude-haiku-5-5/converse");
        // 300 x $0.10 + 2 x $0.50, per million tokens.
        assertThat(sum("opspilot.ai.cost.usd"))
                .isCloseTo(0.000031, within(1e-12));
        assertThat(sum("opspilot.ai.unpriced.calls")).isZero();
    }
}
```

Imports: as in `BedrockTest`, plus `com.rajkumarpanda.agents.chat.IntentClassifier.Intent` and
`com.rajkumarpanda.agents.chat.aws.FakeBedrock`.

Result (2026-12-05): the test passes; one request, to Haiku's profile, priced at $0.000031.

## 2. Fewer attempts

The AWS SDK reads its retry mode when a client is built: from the system property `aws.retryMode`, the environment
variable `AWS_RETRY_MODE` or the profile file. In the test, the client is built while the Spring context starts, so
the property must be set before that, in a static block of `BedrockTest`:

```java
    static {
        // The AWS SDK's newer default (from 2.58.0): three attempts.
        System.setProperty("aws.retryMode", "standard");
    }
```

and the assertion becomes `assertThat(bedrock.paths).hasSize(3);`.

Result (2026-12-05): "Throttled: 3 attempts in 3421 ms" (four attempts without the property).

On ECS, set it for the container: `{ "name": "AWS_RETRY_MODE", "value": "standard" }` in the task definition's
`environment`, and `AWS_MAX_ATTEMPTS` to choose the number. The variable applies to every AWS client in the
process, which is what you want here: Bedrock is the only one.

## 3. Your own estimate

There is no single answer; here is the method with the chapter's numbers.

- Infrastructure, fixed: about $171 a month (Table 22.3).
- Model, per turn: $0.00532 with Sonnet 5.5, $0.000282 with Haiku 5.5 (Table 22.4).
- Break-even with Sonnet: 171 / 0.00532 = about 32,000 turns a month, or about 1,070 a day.
- With Haiku: 171 / 0.000282 = about 607,000 turns a month, about 20,000 a day.

Below the break-even, infrastructure is the larger bill: one task instead of two, ARM, and VPC endpoints instead of a
NAT gateway save the most. Above it, the model is: caching, budgets (Chapter 20) and a cheaper model per step
(Chapter 13) save the most.
