package com.rajkumarpanda.agents.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;

import com.rajkumarpanda.agents.core.RefundRequest.Outcome;

@DataJpaTest
@Import({ PostgresTestContainer.class, RefundService.class })
class RefundServiceTest {

    @Autowired
    RefundService refunds;

    @Autowired
    RefundRepository repository;

    @Autowired
    OrderRepository orders;

    @Test
    void createsAPendingRefundForTheOrderTotal() {
        RefundRequest request = refunds.request("KRT-10482", 1L, "Broken");

        assertThat(request.outcome()).isEqualTo(Outcome.CREATED);
        assertThat(request.amount()).isEqualByComparingTo(new BigDecimal("49"));
        assertThat(refunds.pending()).singleElement().satisfies(p -> {
            assertThat(p.orderId()).isEqualTo("KRT-10482");
            assertThat(p.customerName()).isEqualTo("Asha Rao");
        });
    }

    @Test
    void askingTwiceChangesNothing() {
        RefundRequest first = refunds.request("KRT-10482", 1L, "Broken");
        RefundRequest second = refunds.request("KRT-10482", 1L, "Broken!");

        assertThat(second.outcome()).isEqualTo(Outcome.ALREADY_OPEN);
        assertThat(second.refundId()).isEqualTo(first.refundId());
        assertThat(repository.findByOrderId("KRT-10482")).hasSize(1);
    }

    @Test
    void theDatabaseAlsoRefusesASecondOpenRefund() {
        refunds.request("KRT-10482", 1L, "Broken");
        Order order = orders.findById("KRT-10482").orElseThrow();

        assertThatThrownBy(() -> repository.saveAndFlush(new Refund(order,
                order.getTotal(), "Sneaky", Instant.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void refusesOtherCustomersAndUndeliveredOrders() {
        assertThat(refunds.request("KRT-10482", 2L, "Mine!").outcome())
                .isEqualTo(Outcome.NOT_ELIGIBLE);
        assertThat(refunds.request("KRT-20931", 1L, "Changed my mind")
                .outcome()).isEqualTo(Outcome.NOT_ELIGIBLE);
        assertThat(repository.count()).isZero();
    }

    @Test
    void aPersonDecidesExactlyOnce() {
        Long id = refunds.request("KRT-10482", 1L, "Broken").refundId();

        refunds.approve(id, "priya");

        Refund refund = repository.findById(id).orElseThrow();
        assertThat(refund.getStatus()).isEqualTo(RefundStatus.APPROVED);
        assertThat(refund.getDecidedBy()).isEqualTo("priya");
        assertThat(refunds.pending()).isEmpty();
        assertThatThrownBy(() -> refunds.reject(id, "sam"))
                .isInstanceOf(IllegalStateException.class);
    }
}
