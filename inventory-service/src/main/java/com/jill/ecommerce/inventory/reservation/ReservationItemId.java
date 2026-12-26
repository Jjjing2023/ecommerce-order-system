package com.jill.ecommerce.inventory.reservation;

import java.io.Serializable;
import java.util.UUID;

import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReservationItemId implements Serializable {

    private UUID reservationId;
    private UUID productId;

    ReservationItemId(UUID productId) {
        this.productId = productId;
    }

}
