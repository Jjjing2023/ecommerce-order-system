package com.jill.ecommerce.payment.gateway;

import java.math.BigDecimal;
import java.util.Optional;

interface PaymentGateway {
    ChargeStatus charge(String idempotencyKey, BigDecimal amount, String paymentToken);

    Optional<ChargeStatus> query(String idempotencyKey);
}
