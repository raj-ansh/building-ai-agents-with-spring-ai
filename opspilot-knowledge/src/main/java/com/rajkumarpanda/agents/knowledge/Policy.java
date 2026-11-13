package com.rajkumarpanda.agents.knowledge;

import java.util.List;

/** One policy PDF and who may read it. */
public record Policy(String file, String audience) {

    public static final String CUSTOMER = "customer";
    public static final String STAFF = "staff";

    /** Every PDF in src/main/resources/policies. */
    public static final List<Policy> ALL = List.of(
            new Policy("returns-and-refunds.pdf", CUSTOMER),
            new Policy("shipping-and-delivery.pdf", CUSTOMER),
            new Policy("warranty.pdf", CUSTOMER),
            new Policy("staff-refund-handbook.pdf", STAFF));
}
