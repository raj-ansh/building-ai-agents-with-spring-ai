package com.rajkumarpanda.agents.memory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.tools.OrderTools;

/** The model may suggest a preference. The allow-list decides. */
@Component
public class PreferenceTools {

    private static final Logger log =
            LoggerFactory.getLogger(PreferenceTools.class);

    private final CustomerPreferences preferences;

    public PreferenceTools(CustomerPreferences preferences) {
        this.preferences = preferences;
    }

    @Tool(name = "rememberPreference", description = """
            Save a preference for future conversations. Use this only when
            the customer clearly asks you to remember it. Never save
            anything else about the customer.""")
    public String rememberPreference(
            @ToolParam(description = """
                    One of CONTACT_CHANNEL, DELIVERY_SLOT, REPLY_LENGTH""")
            String key,
            @ToolParam(description = """
                    CONTACT_CHANNEL: EMAIL, PHONE or SMS. DELIVERY_SLOT:
                    MORNING, AFTERNOON or EVENING. REPLY_LENGTH: SHORT or
                    DETAILED.""")
            String value,
            ToolContext context) {
        Long customerId = OrderTools.customerId(context);
        boolean saved = preferences.remember(customerId, key, value);
        log.info("tool rememberPreference({}, {}) for customer {}: {}",
                key, value, customerId, saved ? "saved" : "refused");
        return saved ? "Saved."
                : "Not saved: OpsPilot cannot remember this. Tell the "
                        + "customer so.";
    }
}
