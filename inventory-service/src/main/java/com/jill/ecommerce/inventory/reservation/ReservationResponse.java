package com.jill.ecommerce.inventory.reservation;

import java.util.List;
import java.util.UUID;

public record ReservationResponse(UUID reservationId, UUID orderId, ReservationStatus status,
        List<ReservationItemResponse> items) {

    public static ReservationResponse from(Reservation reservation) {
        return new ReservationResponse(reservation.getId(), reservation.getOrderId(), reservation.getStatus(),
                reservation.getItems().stream().map(ReservationItemResponse::from).toList());
    }
}
