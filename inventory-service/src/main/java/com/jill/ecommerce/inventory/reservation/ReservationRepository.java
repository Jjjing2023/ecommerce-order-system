package com.jill.ecommerce.inventory.reservation;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    Optional<Reservation> findByOrderId(UUID orderId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
                    UPDATE Reservation r
                    SET r.status = :to,
                        r.updatedAt = CURRENT_TIMESTAMP
                    WHERE r.orderId = :orderId AND r.status = :from
            """)
    int updateStatus(@Param("orderId") UUID orderId,
            @Param("from") ReservationStatus from,
            @Param("to") ReservationStatus to);

}
