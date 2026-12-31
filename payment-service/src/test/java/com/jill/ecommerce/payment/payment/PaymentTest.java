package com.jill.ecommerce.payment.payment;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PaymentTest {

    @Test
    void refusesTransitionFromFinalStatus() {
        Payment payment = new Payment(UUID.randomUUID(), new BigDecimal("49.99"), "tok_success");
        payment.markSucceeded();

        assertThatThrownBy(() -> payment.markFailed("Again"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void resolvesOnlyUnknownPayments() {
        Payment payment = new Payment(UUID.randomUUID(), new BigDecimal("49.99"), "tok_success");

        assertThatThrownBy(payment::resolveSucceeded).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesRefundOfPaymentThatDidNotSucceed() {
        Payment payment = new Payment(UUID.randomUUID(), new BigDecimal("49.99"), "tok_decline");
        payment.markFailed("Declined by payment provider");

        assertThatThrownBy(payment::markRefunded).isInstanceOf(IllegalStateException.class);
    }

}
