package com.jill.ecommerce.order.inventory;

import java.util.List;
import java.util.UUID;

record ReserveRequest(UUID orderId, List<ReserveItem> items) {

}
