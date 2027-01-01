package com.jill.ecommerce.payment.payment;

import java.util.UUID;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByOrderId(UUID orderId);

    List<Payment> findTop100ByStatusOrderByUpdatedAtAsc(PaymentStatus status);

    long countByStatus(PaymentStatus status);
}
