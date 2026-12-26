package com.jill.ecommerce.inventory.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.inventory.TestcontainersConfiguration;
import com.jill.ecommerce.inventory.product.Product;
import com.jill.ecommerce.inventory.product.ProductRepository;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
public class ReservationRepositoryTest {

    @Autowired
    ReservationRepository reservationRepository;

    @Autowired
    ProductRepository productRepository;

    @Autowired
    EntityManager entityManager;

    @Test
    void saveReservationWithItemsAndFindsItByOrderId() {
        Product product = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = UUID.randomUUID();

        Reservation reservation = new Reservation(orderId);
        reservation.addItem(product.getId(), 2, new BigDecimal("49.99"));
        reservationRepository.saveAndFlush(reservation);
        entityManager.clear();

        Reservation found = reservationRepository.findByOrderId(orderId).orElseThrow();

        assertThat(found.getStatus()).isEqualTo(ReservationStatus.RESERVED);
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.getItems()).singleElement().satisfies(item -> {
            assertThat(item.getProductId()).isEqualTo(product.getId());
            assertThat(item.getId().getReservationId()).isEqualTo(found.getId());
            assertThat(item.getQty()).isEqualTo(2);
            assertThat(item.getUnitPrice()).isEqualByComparingTo("49.99");
        });
    }

    @Test
    void findByOrderIdReturnsEmptyWhenNotFound() {
        assertThat(reservationRepository.findByOrderId(UUID.randomUUID())).isEmpty();
    }

}
