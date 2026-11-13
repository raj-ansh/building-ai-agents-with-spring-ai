package com.rajkumarpanda.agents.knowledge;

import java.util.List;

/**
 * Questions with a known answer: the policy and a phrase from it. Small,
 * hand-written and checked by a person; Chapter 18 grows this idea into an
 * evaluation suite.
 */
record GoldenQuestions(String question, String source, String phrase) {

    static final List<GoldenQuestions> ALL = List.of(
            q("How many days do I have to return a table lamp?",
                    "returns-and-refunds.pdf", "30 days of delivery"),
            q("Can I return headphones after three weeks?",
                    "returns-and-refunds.pdf", "14 days of delivery"),
            q("My vase arrived broken. What should I do?",
                    "returns-and-refunds.pdf", "48 hours of delivery"),
            q("When will my card refund reach my account?",
                    "returns-and-refunds.pdf", "5 to 7 working"),
            q("Is there a fee to return a sofa I no longer want?",
                    "returns-and-refunds.pdf", "499 rupees"),
            q("Do I pay for delivery on a 500 rupee order?",
                    "shipping-and-delivery.pdf", "79 rupees"),
            q("Until what time can I order for next-day delivery?",
                    "shipping-and-delivery.pdf", "before 1 pm"),
            q("My parcel is four days late. What can I get?",
                    "shipping-and-delivery.pdf", "voucher worth"),
            q("What time is the evening delivery slot?",
                    "shipping-and-delivery.pdf", "4 pm to 8 pm"),
            q("How long is the warranty on a sofa?",
                    "warranty.pdf", "2 years from delivery"),
            q("Does the warranty cover water damage?",
                    "warranty.pdf", "water damage"),
            q("How soon does a technician come after a furniture claim?",
                    "warranty.pdf", "7 working"),
            q("Who must approve a refund of 25,000 rupees?",
                    "staff-refund-handbook.pdf", "Finance team"),
            q("When should I send a refund to the risk team?",
                    "staff-refund-handbook.pdf", "more than 3 refunds"));

    static final List<String> OFF_TOPIC = List.of(
            "What is the capital of France?",
            "Tell me a joke about cats.",
            "How do I reset my router password?");

    private static GoldenQuestions q(String question, String source,
            String phrase) {
        return new GoldenQuestions(question, source, phrase);
    }

    /** PDF text has line breaks in odd places; compare without them. */
    boolean answeredBy(String source, String text) {
        return this.source.equals(source)
                && text.replaceAll("\\s+", " ").contains(phrase);
    }
}
