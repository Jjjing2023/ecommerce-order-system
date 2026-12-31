package com.jill.ecommerce.payment.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private UUID orderId;

    private BigDecimal amount;

    private String paymentToken;

    @Enumerated(EnumType.STRING)
    private PaymentStatus status;

    private String failureReason;

    @Version
    private long version;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    public Payment(UUID orderId, BigDecimal amount, String paymentToken) {
        this.orderId = orderId;
        this.amount = amount;
        this.paymentToken = paymentToken;
        this.status = PaymentStatus.PENDING;
    }

    public void markSucceeded() {
        transitionTo(PaymentStatus.PENDING, PaymentStatus.SUCCEEDED, null);
    }

    public void markFailed(String reason) {
        transitionTo(PaymentStatus.PENDING, PaymentStatus.FAILED, reason);
    }

    public void markUnknown() {
        transitionTo(PaymentStatus.PENDING, PaymentStatus.UNKNOWN, null);
    }

    public void resolveSucceeded() {
        transitionTo(PaymentStatus.UNKNOWN, PaymentStatus.SUCCEEDED, null);
    }

    public void resolveFailed(String reason) {
        transitionTo(PaymentStatus.UNKNOWN, PaymentStatus.FAILED, reason);
    }

    public void markRefunded() {
        transitionTo(PaymentStatus.SUCCEEDED, PaymentStatus.REFUNDED, null);
    }

    private void transitionTo(PaymentStatus expected, PaymentStatus target, String reason) {
        if (status != expected) {
            throw new IllegalStateException("Cannot move payment " + id + " from " + status + " to " + target);
        }
        this.status = target;
        this.failureReason = reason;
    }

}
