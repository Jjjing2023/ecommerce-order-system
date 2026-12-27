package com.jill.ecommerce.inventory.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.inventory.TestcontainersConfiguration;
import com.jill.ecommerce.inventory.product.Product;
import com.jill.ecommerce.inventory.product.ProductRepository;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ReservationServiceTest {

    @Autowired
    ReservationService reservationService;

    @Autowired
    ProductRepository productRepository;

    @Autowired
    ReservationRepository reservationRepository;

    @Test
    void reservesStockAndSnapshotsUnitPrice() {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = UUID.randomUUID();

        ReservationResponse response = reservationService
                .reserve(new ReserveRequest(orderId, List.of(new ReserveItemRequest(keyboard.getId(), 3))));

        assertThat(response.orderId()).isEqualTo(orderId);
        assertThat(response.status()).isEqualTo(ReservationStatus.RESERVED);
        assertThat(response.items()).singleElement().satisfies(item -> {
            assertThat(item.productId()).isEqualTo(keyboard.getId());
            assertThat(item.qty()).isEqualTo(3);
            assertThat(item.unitPrice()).isEqualByComparingTo("49.99");
        });
        Product reloaded = productRepository.findById(keyboard.getId()).orElseThrow();
        assertThat(reloaded.getAvailableQty()).isEqualTo(7);
        assertThat(reloaded.getReservedQty()).isEqualTo(3);
    }

    @Test
    void mergesDuplicateProductLines() {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = UUID.randomUUID();

        ReservationResponse response = reservationService
                .reserve(new ReserveRequest(orderId, List.of(new ReserveItemRequest(keyboard.getId(), 2),
                        new ReserveItemRequest(keyboard.getId(), 3))));

        assertThat(response.items()).singleElement().satisfies(item -> {
            assertThat(item.qty()).isEqualTo(5);
        });

        Product reloaded = productRepository.findById(keyboard.getId()).orElseThrow();
        assertThat(reloaded.getAvailableQty()).isEqualTo(5);
        assertThat(reloaded.getReservedQty()).isEqualTo(5);
    }

    @Test
    void rejectsInsufficientStock() {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 1));
        UUID orderId = UUID.randomUUID();

        assertThatThrownBy(() -> reservationService
                .reserve(new ReserveRequest(orderId, List.of(new ReserveItemRequest(keyboard.getId(), 2)))))
                .isInstanceOf(ProductNotReservableException.class);

        Product reloaded = productRepository.findById(keyboard.getId()).orElseThrow();
        assertThat(reloaded.getAvailableQty()).isEqualTo(1);
    }

    @Test
    void rejectsInactiveProduct() {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = UUID.randomUUID();
        productRepository.updateActive(keyboard.getId(), false);

        assertThatThrownBy(() -> reservationService
                .reserve(new ReserveRequest(orderId, List.of(new ReserveItemRequest(keyboard.getId(), 1)))))
                .isInstanceOf(ProductNotReservableException.class);
    }

    @Test
    void rejectsUnknownProduct() {
        UUID orderId = UUID.randomUUID();
        assertThatThrownBy(() -> reservationService
                .reserve(new ReserveRequest(orderId, List.of(new ReserveItemRequest(UUID.randomUUID(), 1)))))
                .isInstanceOf(ProductNotReservableException.class);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rollsBackEarlierItemsWhenLaterItemFails() {
        Product a = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        Product b = productRepository.save(new Product("Mouse", new BigDecimal("19.99"), 10));

        UUID first = a.getId().compareTo(b.getId()) < 0 ? a.getId() : b.getId();
        UUID second = first.equals(a.getId()) ? b.getId() : a.getId();

        try {
            assertThatThrownBy(
                    () -> reservationService.reserve(new ReserveRequest(UUID.randomUUID(),
                            List.of(new ReserveItemRequest(second, 11),
                                    new ReserveItemRequest(first, 3)))))
                    .isInstanceOf(ProductNotReservableException.class);
            Product reloaded = productRepository.findById(first).orElseThrow();
            assertThat(reloaded.getAvailableQty()).isEqualTo(10);
            assertThat(reloaded.getReservedQty()).isZero();
        } finally {
            productRepository.deleteAllById(List.of(a.getId(), b.getId()));
        }
    }

    @Test
    void returnsExistingReservationWhenOrderIdRepeats() {
        Product product = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = UUID.randomUUID();

        ReservationResponse first = reservationService
                .reserve(new ReserveRequest(orderId, List.of(new ReserveItemRequest(product.getId(), 3))));
        ReservationResponse second = reservationService
                .reserve(new ReserveRequest(orderId, List.of(new ReserveItemRequest(product.getId(), 3))));

        assertThat(second.reservationId()).isEqualTo(first.reservationId());

        Product reloaded = productRepository.findById(product.getId()).orElseThrow();
        assertThat(reloaded.getAvailableQty()).isEqualTo(7);
        assertThat(reloaded.getReservedQty()).isEqualTo(3);

    }

    @Test
    void confirmRemovesReservedStock() {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = reserve(keyboard, 3);

        reservationService.confirm(orderId);

        assertStock(keyboard, 7, 0);
        assertThat(reservationRepository.findByOrderId(orderId).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.CONFIRMED);
    }

    @Test
    void confirmTwiceHasNoDuplicateEffect() {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = reserve(keyboard, 3);

        reservationService.confirm(orderId);
        reservationService.confirm(orderId);

        assertStock(keyboard, 7, 0);
    }

    @Test
    void releaseReturnsStockToAvailable() {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = reserve(keyboard, 3);

        reservationService.release(orderId);

        assertStock(keyboard, 10, 0);
        assertThat(reservationRepository.findByOrderId(orderId).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.RELEASED);
    }

    @Test
    void releaseTwiceHasNoDuplicateEffect() {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = reserve(keyboard, 3);

        reservationService.release(orderId);
        reservationService.release(orderId);

        assertStock(keyboard, 10, 0);
    }

    private UUID reserve(Product product, int qty) {
        UUID orderId = UUID.randomUUID();
        reservationService.reserve(new ReserveRequest(orderId, List.of(new ReserveItemRequest(product.getId(), qty))));
        return orderId;
    }

    private void assertStock(Product product, int availableQty, int reservedQty) {
        Product reloaded = productRepository.findById(product.getId()).orElseThrow();
        assertThat(reloaded.getAvailableQty()).isEqualTo(availableQty);
        assertThat(reloaded.getReservedQty()).isEqualTo(reservedQty);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentOrdersNeverOversell() throws Exception {
        Product product = productRepository.save(new Product("Limited", new BigDecimal("10.00"), 5));
        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<UUID> orderIds = new ArrayList<>();
        List<Future<Boolean>> results = new ArrayList<>();

        try {
            for (int i = 0; i < threads; i++) {
                UUID orderId = UUID.randomUUID();
                orderIds.add(orderId);
                results.add(executor.submit(() -> {
                    start.await();
                    try {
                        reservationService.reserve(
                                new ReserveRequest(orderId, List.of(new ReserveItemRequest(product.getId(), 3))));
                        return true;
                    } catch (ProductNotReservableException e) {
                        return false;
                    }
                }));
            }
            start.countDown();

            int successes = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) {
                    successes++;
                }
            }

            assertThat(successes).isEqualTo(1);
            assertStock(product, 2, 3);
        } finally {
            executor.shutdown();
            for (UUID orderId : orderIds) {
                reservationRepository.findByOrderId(orderId).ifPresent(reservationRepository::delete);
            }
            productRepository.deleteById(product.getId());
        }
    }

}
