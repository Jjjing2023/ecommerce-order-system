package com.jill.ecommerce.inventory.reservation;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

public record ReserveRequest(@NotNull UUID orderId, @NotEmpty @Valid List<ReserveItemRequest> items) {

}
