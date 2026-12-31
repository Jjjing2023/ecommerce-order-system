package com.jill.ecommerce.payment.messaging;

import java.util.UUID;

public record PaymentFailed(UUID orderId, String reason) {

}
