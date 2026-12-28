package com.jill.ecommerce.order.order;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Embeddable;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderItemId implements Serializable {
    private UUID orderId;
    private UUID productId;

    OrderItemId(UUID productId) {
        this.productId = productId;
    }
}
