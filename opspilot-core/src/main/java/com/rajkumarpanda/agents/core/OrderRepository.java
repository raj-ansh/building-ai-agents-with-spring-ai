package com.rajkumarpanda.agents.core;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, String> {

    List<Order> findByCustomerIdOrderByPlacedOnDesc(Long customerId);

    Optional<Order> findByIdAndCustomerId(String id, Long customerId);

    List<Order> findTop10ByIdStartingWithOrderByIdAsc(String prefix);
}
