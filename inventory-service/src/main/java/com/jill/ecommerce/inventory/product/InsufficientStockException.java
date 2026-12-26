package com.jill.ecommerce.inventory.product;

import java.util.UUID;

public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(UUID id) {
        super("Insufficient stock for product " + id);
    }
}
