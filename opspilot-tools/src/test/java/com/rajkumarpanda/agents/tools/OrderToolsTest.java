package com.rajkumarpanda.agents.tools;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.core.OrderService;

/** The tools as plain Java methods, against the real demo database. */
@DataJpaTest
@Import({ PostgresTestContainer.class, OrderService.class,
        ShippingService.class, OrderTools.class })
class OrderToolsTest {

    static final ToolContext ASHA = new ToolContext(
            Map.of(OrderTools.CUSTOMER_ID, 1L));
    static final ToolContext DANIEL = new ToolContext(
            Map.of(OrderTools.CUSTOMER_ID, 2L));

    @Autowired
    OrderTools tools;

    @Test
    void findsTheCustomersOwnOrder() {
        assertThat(tools.findOrder("KRT-10482", ASHA).item())
                .isEqualTo("Table lamp");
    }

    @Test
    void doesNotRevealOtherCustomersOrders() {
        assertThatThrownBy(() -> tools.findOrder("KRT-10482", DANIEL))
                .isInstanceOf(OrderNotFoundException.class)
                .hasMessageContaining("No order KRT-10482 found")
                .hasMessageNotContaining("Asha");
    }

    @Test
    void listsOnlyTheCustomersOrders() {
        assertThat(tools.listMyOrders(DANIEL))
                .extracting(o -> o.orderId())
                .containsExactly("KRT-31107", "KRT-31544");
    }

    @Test
    void reportsShippingStates() {
        assertThat(tools.getShippingStatus("KRT-10482", ASHA).state())
                .isEqualTo("DELIVERED");
        assertThat(tools.getShippingStatus("KRT-20931", ASHA).state())
                .isEqualTo("NOT_SHIPPED_YET");
        ShipmentStatus inTransit = tools.getShippingStatus("KRT-31107", DANIEL);
        assertThat(inTransit.state()).isEqualTo("IN_TRANSIT");
        assertThat(inTransit.estimatedDelivery()).hasToString("2026-11-06");
    }

    @Test
    void refusesToRunWithoutACustomer() {
        assertThatThrownBy(() -> tools.listMyOrders(new ToolContext(Map.of())))
                .isInstanceOf(IllegalStateException.class);
    }
}
