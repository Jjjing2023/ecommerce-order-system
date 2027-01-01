package com.jill.ecommerce.order.order;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.jill.ecommerce.order.inventory.InventoryClient;
import com.jill.ecommerce.order.inventory.InventoryUnavailableException;
import com.jill.ecommerce.order.inventory.ReservationRejectedException;
import com.jill.ecommerce.order.inventory.ReserveItem;
import com.jill.ecommerce.order.inventory.ReservedItem;
import com.jill.ecommerce.order.messaging.ConfirmReservation;
import com.jill.ecommerce.order.messaging.KafkaTopicConfig;
import com.jill.ecommerce.order.messaging.Outbox;
import com.jill.ecommerce.order.messaging.RefundPayment;
import com.jill.ecommerce.order.messaging.ReleaseReservation;
import com.jill.ecommerce.order.messaging.RequestPayment;

@Service
public class OrderService {
    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository orderRepository;
    private final InventoryClient inventoryClient;
    private final TransactionTemplate transactionTemplate;
    private final Duration paymentTimeout;
    private final Outbox outbox;

    public OrderService(OrderRepository orderRepository, InventoryClient inventoryClient,
            TransactionTemplate transactionTemplate, @Value("${order.payment-timeout}") Duration paymentTimeout,
            Outbox outbox) {
        this.orderRepository = orderRepository;
        this.inventoryClient = inventoryClient;
        this.transactionTemplate = transactionTemplate;
        this.paymentTimeout = paymentTimeout;
        this.outbox = outbox;
    }

    public OrderResponse placeOrder(UUID customerId, String idempotencyKey, String paymentToken,
            List<OrderItemRequest> items) {
        Optional<OrderResponse> existing = findByIdempotencyKey(customerId, idempotencyKey);
        if (existing.isPresent()) {
            log.info("Order {} returned for repeated idempotency key", existing.get().id());
            return existing.get();
        }

        Map<UUID, Integer> qtyByProductId = items.stream()
                .collect(Collectors.toMap(
                        OrderItemRequest::productId, OrderItemRequest::qty, Integer::sum, TreeMap::new));

        UUID orderId;
        try {
            orderId = transactionTemplate.execute(status -> {
                Order order = new Order(customerId, idempotencyKey, paymentToken);
                qtyByProductId.forEach(order::addItem);
                return orderRepository.saveAndFlush(order).getId();
            });
        } catch (DataIntegrityViolationException e) {
            log.info("Concurrent request with the same idempotency key; returning the existing order");
            return findByIdempotencyKey(customerId, idempotencyKey).orElseThrow();
        }
        log.info("Order {} created for customer {}", orderId, customerId);

        List<ReserveItem> reserveItems = qtyByProductId.entrySet().stream()
                .map(entry -> new ReserveItem(entry.getKey(), entry.getValue()))
                .toList();
        return reserveInventory(orderId, reserveItems);
    }

    public void resumeCreatedOrder(UUID orderId) {
        List<ReserveItem> reserveItems = transactionTemplate.execute(status -> {
            Order order = orderRepository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
            if (order.getStatus() != OrderStatus.CREATED) {
                return List.<ReserveItem>of();
            }
            return order.getItems().stream()
                    .map(item -> new ReserveItem(item.getProductId(), item.getQty()))
                    .toList();
        });
        if (reserveItems.isEmpty()) {
            log.info("Order {} is no longer CREATED; recovery skipped", orderId);
            return;
        }
        log.info("Retrying inventory reservation for order {}", orderId);
        reserveInventory(orderId, reserveItems);
    }

    public OrderResponse reserveInventory(UUID orderId, List<ReserveItem> reserveItems) {
        try {
            List<ReservedItem> reserved = inventoryClient.reserve(orderId, reserveItems);
            return update(orderId, order -> {
                order.markPaymentPending(reserved, Instant.now().plus(paymentTimeout));
                outbox.add(orderId, KafkaTopicConfig.PAYMENT_COMMANDS,
                        new RequestPayment(orderId, order.getTotalAmount(), order.getPaymentToken()));
            });
        } catch (ReservationRejectedException e) {
            return update(orderId, order -> order.reject(e.getMessage()));
        } catch (InventoryUnavailableException e) {
            log.warn("Order {} stays CREATED because inventory is unavailable; it will be retried", orderId, e);
            return transactionTemplate
                    .execute(status -> OrderResponse.from(orderRepository.findById(orderId).orElseThrow()));
        }
    }

    public void completePayment(UUID orderId) {
        transactionTemplate.executeWithoutResult(status -> {
            Order order = orderRepository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
            switch (order.getStatus()) {
                case PAYMENT_PENDING -> {
                    order.complete();
                    outbox.add(orderId, KafkaTopicConfig.INVENTORY_COMMANDS, new ConfirmReservation(orderId));
                    orderRepository.saveAndFlush(order);
                    log.info("Order {} moved to {}", orderId, order.getStatus());
                }
                case CANCELLED -> {
                    outbox.add(orderId, KafkaTopicConfig.PAYMENT_COMMANDS, new RefundPayment(orderId));
                    log.warn("Order {} is already CANCELLED; refunding the late payment", orderId);
                }
                default -> log.info("Order {} is already {}; payment result ignored", orderId, order.getStatus());
            }
        });
    }

    public void failPayment(UUID orderId, String reason) {
        applyPaymentResult(orderId, order -> {
            order.cancel(reason);
            outbox.add(orderId, KafkaTopicConfig.INVENTORY_COMMANDS, new ReleaseReservation(orderId));
        });
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getOrders(UUID customerId) {
        return orderRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID customerId, UUID orderId) {
        return orderRepository.findByIdAndCustomerId(orderId, customerId)
                .map(OrderResponse::from)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getRecentOrders() {
        return orderRepository.findTop100ByOrderByCreatedAtDesc().stream()
                .map(OrderResponse::from)
                .toList();
    }

    private Optional<OrderResponse> findByIdempotencyKey(UUID customerId, String idempotencyKey) {
        return transactionTemplate.execute(status -> orderRepository
                .findByCustomerIdAndIdempotencyKey(customerId, idempotencyKey)
                .map(OrderResponse::from));
    }

    private void applyPaymentResult(UUID orderId, Consumer<Order> change) {
        transactionTemplate.executeWithoutResult(status -> {
            Order order = orderRepository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
            if (order.getStatus() != OrderStatus.PAYMENT_PENDING) {
                log.info("Order {} already {}; payment result ignored", orderId, order.getStatus());
                return;
            }
            change.accept(order);
            orderRepository.saveAndFlush(order);
            log.info("Order {} moved to {}", orderId, order.getStatus());
        });
    }

    private OrderResponse update(UUID orderId, Consumer<Order> change) {
        return transactionTemplate.execute(status -> {
            Order order = orderRepository.findById(orderId).orElseThrow();
            change.accept(order);
            orderRepository.saveAndFlush(order);
            log.info("Order {} moved to {}", orderId, order.getStatus());
            return OrderResponse.from(order);
        });
    }

}
