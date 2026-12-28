package com.jill.ecommerce.order.order;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;

public record PlaceOrderRequest(@NotEmpty @Valid List<OrderItemRequest> items) {

}
