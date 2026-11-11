package com.rajkumarpanda.agents.memory;

import java.util.Set;

/** The allow-list: the only things OpsPilot may remember long term. */
public enum PreferenceKey {

    CONTACT_CHANNEL("preferred contact channel",
            Set.of("EMAIL", "PHONE", "SMS")),
    DELIVERY_SLOT("preferred delivery time",
            Set.of("MORNING", "AFTERNOON", "EVENING")),
    REPLY_LENGTH("preferred reply length",
            Set.of("SHORT", "DETAILED"));

    private final String label;
    private final Set<String> allowedValues;

    PreferenceKey(String label, Set<String> allowedValues) {
        this.label = label;
        this.allowedValues = allowedValues;
    }

    public String label() {
        return label;
    }

    public boolean allows(String value) {
        return allowedValues.contains(value);
    }
}
