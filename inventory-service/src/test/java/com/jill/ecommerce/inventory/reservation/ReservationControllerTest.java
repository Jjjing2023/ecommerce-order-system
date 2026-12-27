package com.jill.ecommerce.inventory.reservation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.inventory.TestcontainersConfiguration;
import com.jill.ecommerce.inventory.product.Product;
import com.jill.ecommerce.inventory.product.ProductRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
public class ReservationControllerTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ProductRepository productRepository;

    private static final String API_KEY_HEADER = "X-Internal-Api-Key";

    @Value("${internal.api-key}")
    String apiKey;

    @Test
    void reservesStockAndReturnsCreated() {
        Product keyboard = productRepository.save(new Product("Keyboard", new BigDecimal("49.99"), 10));
        UUID orderId = UUID.randomUUID();

        MvcTestResult result = postReservation(orderId, keyboard.getId(), 3);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.orderId").isEqualTo(orderId.toString());
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("RESERVED");
        assertThat(result).bodyJson().extractingPath("$.items[0].qty").isEqualTo(3);
    }

    @Test
    void rejectsNonPositiveQty() {
        MvcTestResult result = postReservation(UUID.randomUUID(), UUID.randomUUID(), 0);

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void returnsConflictsWhenProductNotReservable() {
        MvcTestResult result = postReservation(UUID.randomUUID(), UUID.randomUUID(), 1);

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
    }

    private MvcTestResult postReservation(UUID orderId, UUID productId, int qty) {
        return postReservationWithKey(apiKey, orderId, productId, qty);
    }

    private MvcTestResult postReservationWithKey(String key, UUID orderId, UUID productId, int qty) {
        var request = mvc.post().uri("/internal/reservations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"orderId": "%s", "items": [{"productId": "%s", "qty": %d}]}
                        """.formatted(orderId, productId, qty));
        if (key != null) {
            request.header(API_KEY_HEADER, key);
        }
        return request.exchange();
    }

    @Test
    void rejectsMissingApiKey() {
        MvcTestResult result = postReservationWithKey(null, UUID.randomUUID(), UUID.randomUUID(), 1);

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsWrongApiKey() {
        MvcTestResult result = postReservationWithKey("wrong-key", UUID.randomUUID(), UUID.randomUUID(), 1);

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    }

}
