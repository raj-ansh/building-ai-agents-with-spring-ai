package com.rajkumarpanda.agents.core;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RefundRepository extends JpaRepository<Refund, Long> {

    List<Refund> findByOrderId(String orderId);

    Optional<Refund> findByOrderIdAndStatusIn(String orderId,
            Collection<RefundStatus> statuses);

    List<Refund> findByStatusOrderByRequestedAtAsc(RefundStatus status);
}
