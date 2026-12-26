package com.jill.ecommerce.inventory.reservation;

import java.math.BigDecimal;
import java.util.UUID;

public record ReservationItemResponse(UUID productId, int qty, BigDecimal unitPrice) {

    public static ReservationItemResponse from(ReservationItem item) {
        return new ReservationItemResponse(item.getProductId(), item.getQty(), item.getUnitPrice());
    }

}
