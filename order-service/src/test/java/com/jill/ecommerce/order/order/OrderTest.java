package com.jill.ecommerce.order.order;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.jill.ecommerce.order.inventory.ReservedItem;

class OrderTest {

    @Test
    void refusesTransitionFromFinalStatus() {
        Order order = new Order(UUID.randomUUID(), "key-1", "tok_success");
        order.reject("Out of stock");

        assertThatThrownBy(() -> order.reject("Again"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesReservationMissingAnOrderedProduct() {
        Order order = new Order(UUID.randomUUID(), "key-1", "tok_success");
        order.addItem(UUID.randomUUID(), 1);

        assertThatThrownBy(() -> order.markPaymentPending(
                List.of(new ReservedItem(UUID.randomUUID(), 1, BigDecimal.ONE)), Instant.now()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refusesPaymentResultBeforePaymentIsPending() {
        Order order = new Order(UUID.randomUUID(), "key-1", "tok_success");

        assertThatThrownBy(order::complete)
                .isInstanceOf(IllegalStateException.class);
    }

}