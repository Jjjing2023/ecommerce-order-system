package com.jill.ecommerce.payment.gateway;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "provider_charges")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class ProviderCharge {

    @Id
    private String idempotencyKey;

    private BigDecimal amount;

    private String paymentToken;

    @Enumerated(EnumType.STRING)
    private ChargeStatus status;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;

    ProviderCharge(String idempotencyKey, BigDecimal amount, String paymentToken, ChargeStatus status) {
        this.idempotencyKey = idempotencyKey;
        this.amount = amount;
        this.paymentToken = paymentToken;
        this.status = status;
    }

    void settle() {
        if (status == ChargeStatus.PENDING) {
            status = ChargeStatus.SUCCEEDED;
        }
    }

    void refund() {
        if (status == ChargeStatus.REFUNDED) {
            return;
        }
        if (status != ChargeStatus.SUCCEEDED) {
            throw new IllegalStateException("Cannot refund charge " + idempotencyKey + " in status " + status);
        }
        status = ChargeStatus.REFUNDED;
    }

}
