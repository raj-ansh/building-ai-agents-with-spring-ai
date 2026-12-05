package com.rajkumarpanda.agents.chat.observe;

import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.util.StringUtils;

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
        prices.cost(model(context, response),
                        response.getMetadata().getUsage())
                .ifPresentOrElse(
                        usd -> meters.counter("opspilot.ai.cost.usd",
                                callTags).increment(usd.doubleValue()),
                        () -> meters.counter("opspilot.ai.unpriced.calls",
                                callTags).increment());
    }

    /**
     * Chapter 22: Bedrock's answers do not name the model. Then the price
     * is the one of the model the request asked for.
     */
    private static String model(ChatModelObservationContext context,
            ChatResponse response) {
        String answered = response.getMetadata().getModel();
        if (StringUtils.hasText(answered)) {
            return answered;
        }
        ChatOptions asked = context.getRequest().getOptions();
        return asked != null && asked.getModel() != null
                ? asked.getModel() : "";
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof ChatModelObservationContext;
    }
}
