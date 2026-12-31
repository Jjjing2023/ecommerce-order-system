package com.jill.ecommerce.order.messaging;

import java.util.UUID;

public record PaymentFailed(UUID orderId, String reason) {

}
