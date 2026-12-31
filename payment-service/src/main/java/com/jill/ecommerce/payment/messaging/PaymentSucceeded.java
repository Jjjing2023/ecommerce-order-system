package com.jill.ecommerce.payment.messaging;

import java.util.UUID;

public record PaymentSucceeded(UUID orderId) {

}
