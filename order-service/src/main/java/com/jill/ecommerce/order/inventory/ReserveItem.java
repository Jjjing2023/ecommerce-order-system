package com.jill.ecommerce.order.inventory;

import java.util.UUID;

public record ReserveItem(UUID productId, int qty) {

}
