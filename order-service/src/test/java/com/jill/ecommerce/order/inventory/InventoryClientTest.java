package com.jill.ecommerce.order.inventory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;

import java.net.SocketTimeoutException;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

public class InventoryClientTest {

    private static final String URL = "http://inventory/internal/reservations";
    private static final UUID ORDER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID PRODUCT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private MockRestServiceServer server;
    private InventoryClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://inventory");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new InventoryClient(builder.build(), "test-key");
    }

    @Test
    void returnsReservedItemsWithValidatedPrices() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Api-Key", "test-key"))
                .andExpect(content().json("""
                        {"orderId": "%s", "items": [{"productId": "%s", "qty": 2}]}
                        """.formatted(ORDER_ID, PRODUCT_ID)))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"reservationId": "33333333-3333-3333-3333-333333333333",
                                 "orderId": "%s", "status": "RESERVED",
                                 "items": [{"productId": "%s", "qty": 2, "unitPrice": 49.99}]}
                                """.formatted(ORDER_ID, PRODUCT_ID)));

        List<ReservedItem> reserved = client.reserve(ORDER_ID, List.of(new ReserveItem(PRODUCT_ID, 2)));

        assertThat(reserved).singleElement().satisfies(item -> {
            assertThat(item.productId()).isEqualTo(PRODUCT_ID);
            assertThat(item.qty()).isEqualTo(2);
            assertThat(item.unitPrice()).isEqualByComparingTo("49.99");
        });
        server.verify();
    }

    @Test
    void throwsRejectedWhenInventoryReturnsConflict() {
        server.expect(requestTo(URL))
                .andRespond(withStatus(HttpStatus.CONFLICT)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("""
                                {"status": 409, "detail": "Product %s cannot be reserved"}
                                """.formatted(PRODUCT_ID)));

        assertThatThrownBy(() -> client.reserve(ORDER_ID, List.of(new ReserveItem(PRODUCT_ID, 2))))
                .isInstanceOf(ReservationRejectedException.class)
                .hasMessage("Product " + PRODUCT_ID + " cannot be reserved");
    }

    @Test
    void throwsUnavailableWhenInventoryFails() {
        server.expect(requestTo(URL)).andRespond(withServerError());

        assertThatThrownBy(() -> client.reserve(ORDER_ID, List.of(new ReserveItem(PRODUCT_ID, 2))))
                .isInstanceOf(InventoryUnavailableException.class);
    }

    @Test
    void throwsUnavailableWhenInventoryTimesOut() {
        server.expect(requestTo(URL)).andRespond(withException(new SocketTimeoutException("Read timed out")));

        assertThatThrownBy(() -> client.reserve(ORDER_ID, List.of(new ReserveItem(PRODUCT_ID, 2))))
                .isInstanceOf(InventoryUnavailableException.class);
    }

}
