package com.jill.ecommerce.inventory.reservation;

import java.util.UUID;

public class ProductNotReservableException extends RuntimeException {

    public ProductNotReservableException(UUID productId) {
        super("Product " + productId + " cannot be reserved");
    }

}
