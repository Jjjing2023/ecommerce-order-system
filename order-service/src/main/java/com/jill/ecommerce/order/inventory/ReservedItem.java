package com.jill.ecommerce.order.inventory;

import java.math.BigDecimal;
import java.util.UUID;

public record ReservedItem(UUID productId, int qty, BigDecimal unitPrice) {

}
