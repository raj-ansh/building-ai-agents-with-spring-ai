package com.rajkumarpanda.agents.chat;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * What OpsPilot extracts from one customer message. Spring AI turns this
 * record into a JSON schema; the descriptions become part of the schema.
 */
public record TicketTriage(
        @JsonPropertyDescription("What the customer wants. DELIVERY: "
                + "where an order is, late or lost parcels. REFUND: money "
                + "back, returns, damaged items. PRODUCT: questions about "
                + "items. OTHER: anything else.")
        IntentClassifier.Intent intent,

        @JsonPropertyDescription("HIGH if the customer is angry, the "
                + "parcel is lost, or money is at stake; otherwise LOW "
                + "or MEDIUM")
        Urgency urgency,

        // Optional (Chapter 13): a required string forced the model to
        // invent an ID when the message named none.
        @JsonProperty(required = false)
        @JsonPropertyDescription("Kartly order ID copied from the message: "
                + "KRT- and five digits. Leave out if the message has none.")
        String orderId,

        @JsonPropertyDescription("One sentence for the support team")
        String summary) {

    public enum Urgency { LOW, MEDIUM, HIGH }
}
