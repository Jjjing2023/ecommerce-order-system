package com.jill.ecommerce.order.order;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    Optional<Order> findByCustomerIdAndIdempotencyKey(UUID customerId, String idempotencyKey);

    List<Order> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);

    Optional<Order> findByIdAndCustomerId(UUID id, UUID customerId);

    List<Order> findTop100ByOrderByCreatedAtDesc();

    List<Order> findTop100ByStatusAndPaymentDeadlineBeforeOrderByPaymentDeadlineAsc(OrderStatus status, Instant now);

    List<Order> findTop100ByStatusAndCreatedAtBeforeOrderByCreatedAtAsc(OrderStatus status, Instant before);

    long countByStatus(OrderStatus status);
}
