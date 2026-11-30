package com.rajkumarpanda.agents.chat.observe;

import org.springframework.ai.chat.client.observation.ChatClientObservationContext;
import org.springframework.ai.chat.observation.ChatModelObservationContext;

import io.micrometer.common.KeyValue;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationFilter;
import io.micrometer.observation.ObservationView;

/**
 * Adds two tags to every model call: which feature made it, and with
 * which prompt version. Both have few values, so metrics can carry them.
 */
public class CallTags implements ObservationFilter {

    /** The advisor parameter that names the feature. */
    public static final String FEATURE = "opspilot.feature";

    private final String promptVersion;

    public CallTags(String promptVersion) {
        this.promptVersion = promptVersion;
    }

    @Override
    public Observation.Context map(Observation.Context context) {
        if (context instanceof ChatModelObservationContext) {
            context.addLowCardinalityKeyValue(KeyValue.of(
                    "opspilot.prompts.version", promptVersion));
            context.addLowCardinalityKeyValue(KeyValue.of(
                    FEATURE, feature(context)));
        }
        return context;
    }

    /** Walks up the spans to the ChatClient call that started this. */
    private static String feature(Observation.ContextView context) {
        ObservationView parent = context.getParentObservation();
        while (parent != null) {
            Observation.ContextView view = parent.getContextView();
            if (view instanceof ChatClientObservationContext client
                    && client.getRequest().context().get(FEATURE)
                            instanceof String feature) {
                return feature;
            }
            parent = view.getParentObservation();
        }
        return "other";
    }
}
