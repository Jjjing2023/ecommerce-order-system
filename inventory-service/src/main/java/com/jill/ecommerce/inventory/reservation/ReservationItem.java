package com.jill.ecommerce.inventory.reservation;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "reservation_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReservationItem {

    @EmbeddedId
    private ReservationItemId id;

    @MapsId("reservationId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id")
    private Reservation reservation;

    private int qty;

    private BigDecimal unitPrice;

    ReservationItem(Reservation reservation, UUID productId, int qty, BigDecimal unitPrice) {
        this.id = new ReservationItemId(productId);
        this.reservation = reservation;
        this.qty = qty;
        this.unitPrice = unitPrice;
    }

    public UUID getProductId() {
        return id.getProductId();
    }
}
