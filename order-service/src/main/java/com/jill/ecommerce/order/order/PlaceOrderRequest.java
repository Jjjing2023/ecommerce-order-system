package com.jill.ecommerce.order.order;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record PlaceOrderRequest(@NotEmpty @Valid List<OrderItemRequest> items,
        @NotBlank @Size(max = 50) String paymentToken) {
}
