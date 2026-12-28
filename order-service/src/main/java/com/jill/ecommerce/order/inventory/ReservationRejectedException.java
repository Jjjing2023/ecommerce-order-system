package com.jill.ecommerce.order.inventory;

public class ReservationRejectedException extends RuntimeException {

    public ReservationRejectedException(String reason) {
        super(reason);
    }

}
