package com.jill.ecommerce.inventory.product;

import java.math.BigDecimal;
import java.util.UUID;

public record AdminProductResponse(UUID id, String name, BigDecimal price, boolean active, int availableQty,
        int reservedQty) {

    public static AdminProductResponse from(Product product) {
        return new AdminProductResponse(product.getId(), product.getName(), product.getPrice(), product.isActive(),
                product.getAvailableQty(), product.getReservedQty());
    }

}
