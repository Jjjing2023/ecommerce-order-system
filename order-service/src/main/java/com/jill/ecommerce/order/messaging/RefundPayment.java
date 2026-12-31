package com.jill.ecommerce.order.messaging;

import java.util.UUID;

public record RefundPayment(UUID orderId) {

}
