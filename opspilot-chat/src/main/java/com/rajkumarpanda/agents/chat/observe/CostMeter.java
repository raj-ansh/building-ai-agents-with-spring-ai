package com.rajkumarpanda.agents.chat.observe;

import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.observation.ChatModelObservationContext;

import io.micrometer.common.KeyValue;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;

/**
 * Turns the tokens of every model call into two counters: dollars spent,
 * and calls whose price is unknown. An unknown price must be visible; a
 * silent zero looks like a cheap model.
 */
public class CostMeter
        implements ObservationHandler<ChatModelObservationContext> {

    private final MeterRegistry meters;
    private final ModelPrices prices;

    public CostMeter(MeterRegistry meters, ModelPrices prices) {
        this.meters = meters;
        this.prices = prices;
    }

    @Override
    public void onStop(ChatModelObservationContext context) {
        ChatResponse response = context.getResponse();
        if (response == null) {
            return;
        }
        Tags tags = Tags.empty();
        for (KeyValue kv : context.getLowCardinalityKeyValues()) {
            tags = tags.and(kv.getKey(), kv.getValue());
        }
        Tags callTags = tags;
        prices.cost(response.getMetadata().getModel(),
                        response.getMetadata().getUsage())
                .ifPresentOrElse(
                        usd -> meters.counter("opspilot.ai.cost.usd",
                                callTags).increment(usd.doubleValue()),
                        () -> meters.counter("opspilot.ai.unpriced.calls",
                                callTags).increment());
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof ChatModelObservationContext;
    }
}
