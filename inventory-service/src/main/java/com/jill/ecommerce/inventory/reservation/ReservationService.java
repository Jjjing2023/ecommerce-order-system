package com.jill.ecommerce.inventory.reservation;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.inventory.product.ProductRepository;

@Service
public class ReservationService {

    private final ProductRepository productRepository;
    private final ReservationRepository reservationRepository;

    public ReservationService(ProductRepository productRepository, ReservationRepository reservationRepository) {
        this.productRepository = productRepository;
        this.reservationRepository = reservationRepository;
    }

    @Transactional
    public ReservationResponse reserve(ReserveRequest request) {
        Optional<Reservation> existing = reservationRepository.findByOrderId(request.orderId());
        if (existing.isPresent()) {
            return ReservationResponse.from(existing.get());
        }

        Map<UUID, Integer> qtyByProductId = request.items().stream()
                .collect(Collectors.toMap(
                        ReserveItemRequest::productId, ReserveItemRequest::qty, Integer::sum, TreeMap::new));

        Reservation reservation = new Reservation(request.orderId());
        for (Map.Entry<UUID, Integer> entry : qtyByProductId.entrySet()) {
            UUID productId = entry.getKey();
            int qty = entry.getValue();

            if (productRepository.reserveStock(productId, qty) == 0) {
                throw new ProductNotReservableException(productId);
            }
            BigDecimal unitPrice = productRepository.findById(productId).orElseThrow().getPrice();
            reservation.addItem(productId, qty, unitPrice);
        }
        return ReservationResponse.from(reservationRepository.saveAndFlush(reservation));
    }
}
