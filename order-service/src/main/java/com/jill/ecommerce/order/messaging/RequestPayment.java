package com.jill.ecommerce.order.messaging;

import java.math.BigDecimal;
import java.util.UUID;

public record RequestPayment(UUID orderId, BigDecimal amount, String paymentToken) {

}
