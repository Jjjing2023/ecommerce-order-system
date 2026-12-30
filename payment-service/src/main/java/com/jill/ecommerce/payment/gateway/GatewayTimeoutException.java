package com.jill.ecommerce.payment.gateway;

public class GatewayTimeoutException extends RuntimeException {

    public GatewayTimeoutException(String idempotencyKey) {
        super("Payment provider did not respond for charge" + idempotencyKey);
    }

}
