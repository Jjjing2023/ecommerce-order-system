package com.jill.ecommerce.inventory.reservation;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ReserveItemRequest(@NotNull UUID productId, @NotNull @Positive Integer qty) {

}
