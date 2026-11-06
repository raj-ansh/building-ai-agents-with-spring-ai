package com.rajkumarpanda.agents.rawloop;

/**
 * Runs one question through the hand-written agent loop.
 * Usage: mvn -q -pl opspilot-raw-loop exec:java -Dexec.args="question"
 */
public final class RawLoopApp {

    static final String SYSTEM_PROMPT = """
            You are OpsPilot, the support assistant of Kartly, an online
            home-goods shop. Use the tools to look up orders. Never guess
            order details. Answer in two or three short sentences.
            """;

    // US dollars per million tokens for claude-sonnet-5-5.
    // Check the current price list before you rely on these numbers.
    static final double INPUT_PRICE = 2.00;
    static final double CACHE_READ_PRICE = 0.10;
    static final double OUTPUT_PRICE = 10.00;

    private RawLoopApp() {
    }

    public static void main(String[] args) {
        String question = args.length > 0 ? String.join(" ", args)
                : "Where is my order KRT-10482, and what did I buy?";

        ModelConfig config = ModelConfig.fromEnv();
        AgentLoop agent = new AgentLoop(
                new MessagesClient(config), config, SYSTEM_PROMPT,
                KartlyTools.all(), 5, System.out::println);

        System.out.println("Provider: " + config.provider()
                + ", model: " + config.model());
        System.out.println("User: " + question);
        long start = System.nanoTime();
        AgentLoop.Result result = agent.run(question);
        long millis = (System.nanoTime() - start) / 1_000_000;

        System.out.println("OpsPilot: " + result.answer());
        System.out.printf("Steps: %d, time: %.1f s%n",
                result.steps(), millis / 1000.0);
        Usage usage = result.usage();
        System.out.printf("Tokens: %d input, %d from cache, %d output%n",
                usage.inputTokens(), usage.cacheReadTokens(),
                usage.outputTokens());
        if ("anthropic".equals(config.provider())) {
            System.out.printf("Estimated cost: $%.5f%n", usage.cost(
                    INPUT_PRICE, CACHE_READ_PRICE, OUTPUT_PRICE));
        }
    }
}
