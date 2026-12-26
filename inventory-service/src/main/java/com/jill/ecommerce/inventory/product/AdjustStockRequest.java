package com.jill.ecommerce.inventory.product;

import jakarta.validation.constraints.NotNull;

public record AdjustStockRequest(@NotNull Integer delta) {

}
