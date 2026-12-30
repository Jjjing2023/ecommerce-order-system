package com.jill.ecommerce.order.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.jill.ecommerce.order.TestcontainersConfiguration;
import com.jill.ecommerce.order.inventory.InventoryClient;
import com.jill.ecommerce.order.inventory.ReservedItem;
import com.jill.ecommerce.order.security.TestTokens;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public class OrderControllerTest {
    private static final UUID KEYBOARD = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String BODY = """
                        {"items": [{"productId": "%s", "qty": 2}], "paymentToken": "tok_success"}
            """.formatted(KEYBOARD);

    @Autowired
    MockMvcTester mvc;

    @Autowired
    OrderRepository orderRepository;

    @MockitoBean
    InventoryClient inventoryClient;

    @Test
    void placesOrderForCustomerFromToken() {
        when(inventoryClient.reserve(any(), any()))
                .thenReturn(List.of(new ReservedItem(KEYBOARD, 2, new BigDecimal("49.99"))));
        UUID customerId = UUID.randomUUID();

        MvcTestResult result = mvc.post().uri("/api/orders")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(customerId, "CUSTOMER"))
                .header("Idempotency-Key", "key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.ACCEPTED);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("PAYMENT_PENDING");
        assertThat(result).bodyJson().extractingPath("$.totalAmount").isEqualTo(99.98);
        assertThat(orderRepository.findByCustomerIdAndIdempotencyKey(customerId, "key-1")).isPresent();
    }

    @Test
    void rejectsRequestWithoutIdempotencyKey() {
        MvcTestResult result = mvc.post().uri("/api/orders")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(UUID.randomUUID(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(inventoryClient);
    }

    @Test
    void rejectsTooLongIdempotencyKey() {
        MvcTestResult result = mvc.post().uri("/api/orders")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(UUID.randomUUID(), "CUSTOMER"))
                .header("Idempotency-Key", "k".repeat(101))
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(inventoryClient);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
                    {"items": [{"productId": "00000000-0000-0000-0000-000000000001", "qty": 1}]}""",
            """
                    {"items": []}""",
            """
                    {"items": [{"qty": 1}]}""",
            """
                    {"items": [{"productId": "00000000-0000-0000-0000-000000000001", "qty": 0}]}"""
    })
    void rejectsInvalidItems(String body) {
        MvcTestResult result = mvc.post().uri("/api/orders")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(UUID.randomUUID(), "CUSTOMER"))
                .header("Idempotency-Key", "key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(inventoryClient);
    }

    @Test
    void rejectsRequestWithoutToken() {
        MvcTestResult result = mvc.post().uri("/api/orders")
                .header("Idempotency-Key", "key-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void listsOnlyOwnOrdersNewestFirst() {
        UUID alice = UUID.randomUUID();
        Order older = orderRepository.saveAndFlush(new Order(alice, "key-1", "tok_success"));
        Order newer = orderRepository.saveAndFlush(new Order(alice, "key-2", "tok_success"));
        orderRepository.saveAndFlush(new Order(UUID.randomUUID(), "key-1", "tok_success"));

        MvcTestResult result = mvc.get().uri("/api/orders")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(alice, "CUSTOMER"))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$[*].id")
                .isEqualTo(List.of(newer.getId().toString(), older.getId().toString()));
    }

    @Test
    void returnsOwnOrderWithHistory() {
        UUID alice = UUID.randomUUID();
        Order order = orderRepository.saveAndFlush(new Order(alice, "key-1", "tok_success"));

        MvcTestResult result = mvc.get().uri("/api/orders/{id}", order.getId())
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(alice, "CUSTOMER"))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("CREATED");
        assertThat(result).bodyJson().extractingPath("$.history[0].toStatus").isEqualTo("CREATED");
    }

    @Test
    void returnsNotFoundForAnotherCustomersOrder() {
        Order bobsOrder = orderRepository.saveAndFlush(new Order(UUID.randomUUID(), "key-1", "tok_success"));

        MvcTestResult result = mvc.get().uri("/api/orders/{id}", bobsOrder.getId())
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(UUID.randomUUID(), "CUSTOMER"))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
    }

}
