package com.rajkumarpanda.agents.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import({ PostgresTestContainer.class, OrderService.class })
class OrderServiceTest {

    @Autowired
    OrderService orderService;

    @Test
    void flywayLoadsTheDemoOrders() {
        var lamp = orderService.findOrder("KRT-10482").orElseThrow();

        assertThat(lamp.customerName()).isEqualTo("Asha Rao");
        assertThat(lamp.item()).isEqualTo("Table lamp");
        assertThat(lamp.total()).isEqualByComparingTo(new BigDecimal("49"));
        assertThat(lamp.status()).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    void deliveryNotesArePartOfTheSummary() {
        assertThat(orderService.findOrder("KRT-31107").orElseThrow()
                .deliveryNote()).startsWith("Leave at the back door.");
        assertThat(orderService.findOrder("KRT-20931").orElseThrow()
                .deliveryNote()).isNull();
    }

    @Test
    void orderIdsAreCaseAndSpaceTolerant() {
        assertThat(orderService.findOrder(" krt-10482 ")).isPresent();
    }

    @Test
    void unknownOrBlankIdsFindNothing() {
        assertThat(orderService.findOrder("KRT-99999")).isEmpty();
        assertThat(orderService.findOrder(" ")).isEmpty();
        assertThat(orderService.findOrder(null)).isEmpty();
    }

    @Test
    void listsACustomersOrdersNewestFirst() {
        assertThat(orderService.ordersOfCustomer(1L))
                .extracting(OrderSummary::orderId)
                .containsExactly("KRT-20931", "KRT-10482");
    }
}
