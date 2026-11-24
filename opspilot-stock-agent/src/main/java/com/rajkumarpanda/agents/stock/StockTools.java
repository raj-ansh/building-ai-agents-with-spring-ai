package com.rajkumarpanda.agents.stock;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * The warehouse team's own data. In a real company this agent and its
 * data would live in another service, owned by another team.
 */
@Component
public class StockTools {

    private static final Logger log =
            LoggerFactory.getLogger(StockTools.class);

    /** Stock of one product; nextDelivery is null if none is planned. */
    public record StockLevel(String product, int onHand,
            String nextDelivery) {
    }

    static final Map<String, StockLevel> STOCK = Map.of(
            "table lamp", new StockLevel("Table lamp", 0, "2026-12-04"),
            "cotton bedsheet set",
            new StockLevel("Cotton bedsheet set", 14, null),
            "ceramic dinner set",
            new StockLevel("Ceramic dinner set", 3, "2026-12-10"),
            "bath towel", new StockLevel("Bath towel", 40, null),
            "storage basket",
            new StockLevel("Storage basket", 0, "2026-12-01"));

    @Tool(name = "checkStock", description = """
            Units in stock and the next delivery date for one Kartly
            product. Products: Table lamp, Cotton bedsheet set, Ceramic
            dinner set, Bath towel, Storage basket.""")
    public StockLevel checkStock(
            @ToolParam(description = "The product name, e.g. Table lamp")
            String product) {
        log.info("tool checkStock({})", product);
        StockLevel level = STOCK.get(product.trim().toLowerCase());
        if (level == null) {
            throw new IllegalArgumentException("No product named "
                    + product);
        }
        return level;
    }
}
