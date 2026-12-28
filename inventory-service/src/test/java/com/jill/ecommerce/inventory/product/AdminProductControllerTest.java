package com.jill.ecommerce.inventory.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;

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
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.inventory.TestcontainersConfiguration;
import com.jill.ecommerce.inventory.security.TestTokens;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
public class AdminProductControllerTest {

    private static final String ADMIN_TOKEN = TestTokens.bearer("ADMIN");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ProductRepository productRepository;

    @Test
    void createActiveProduct() {
        MvcTestResult result = mvc.post().uri("/api/admin/products")
                .header(HttpHeaders.AUTHORIZATION, ADMIN_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                            {"name": "Keyboard", "price": "49.99", "availableQty": 10}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Keyboard");
        assertThat(result).bodyJson().extractingPath("$.price").isEqualTo(49.99);
        assertThat(result).bodyJson().extractingPath("$.availableQty").isEqualTo(10);
        assertThat(productRepository.findAll())
                .extracting(Product::getName, Product::isActive)
                .contains(tuple("Keyboard", true));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
                    {"price": 10.00, "availableQty": 1}""",
            """
                    {"name": " ", "price": 10.00, "availableQty": 1}""",
            """
                    {"name": "Mouse", "availableQty": 1}""",
            """
                    {"name": "Mouse", "price": 0, "availableQty": 1}""",
            """
                    {"name": "Mouse", "price": 10.001, "availableQty": 1}""",
            """
                    {"name": "Mouse", "price": 10.00}""",
            """
                    {"name": "Mouse", "price": 10.00, "availableQty": -1}"""

    })
    void rejectsInvalidRequests(String body) {
        long countBefore = productRepository.count();

        MvcTestResult result = mvc.post().uri("/api/admin/products")
                .header(HttpHeaders.AUTHORIZATION, ADMIN_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(400);
        assertThat(productRepository.count()).isEqualTo(countBefore);

    }

    @Test
    void updateNameAndPrice() {
        Product product = productRepository.saveAndFlush(new Product("Monitor", new BigDecimal("15.99"), 5));
        MvcTestResult result = mvc.put().uri("/api/admin/products/{id}", product.getId())
                .header(HttpHeaders.AUTHORIZATION, ADMIN_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "new_monitor", "price": "20.00"}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        productRepository.flush();
        assertThat(product.getName()).isEqualTo("new_monitor");
        assertThat(product.getPrice()).isEqualByComparingTo(new BigDecimal("20.00"));
        assertThat(product.getVersion()).isEqualTo(1L);
    }

    @Test
    void returnsNotFoundForUnknownProduct() {
        UUID id = UUID.randomUUID();
        MvcTestResult result = mvc.put().uri("/api/admin/products/{id}", id)
                .header(HttpHeaders.AUTHORIZATION, ADMIN_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                            {"name": "test", "price": 10.00}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(404);
        assertThat(result).bodyJson().extractingPath("$.detail").asString().contains(id.toString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
                    {"name": " ", "price": 1}""",
            """
                    {"price": 1}""",
            """
                    {"name": "test"}""",
            """
                    {"name": "test", "price": 0}""",
            """
                    {"name": "test", "price": 2.333}"""
    })
    void rejectsInvalidUpdate(String body) {
        Product product = productRepository.saveAndFlush(new Product("active", new BigDecimal("10.00"), 5));
        MvcTestResult result = mvc.put().uri("/api/admin/products/{id}", product.getId())
                .header(HttpHeaders.AUTHORIZATION, ADMIN_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        productRepository.flush();
        assertThat(product.getName()).isEqualTo("active");
        assertThat(product.getPrice()).isEqualByComparingTo(new BigDecimal("10.00"));
        assertThat(product.getVersion()).isEqualTo(0L);
    }

    private MvcTestResult patchStock(UUID id, String body) {
        return mvc.patch().uri("/api/admin/products/{id}/stock", id)
                .header(HttpHeaders.AUTHORIZATION, ADMIN_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    @Test
    void increasesStock() {
        Product product = productRepository.saveAndFlush(new Product("Keyborad", new BigDecimal("49.99"), 10));

        MvcTestResult result = patchStock(product.getId(), """
                    {"delta": 5}
                """);

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.availableQty").isEqualTo(15);
        Product reload = productRepository.findById(product.getId()).orElseThrow();
        assertThat(reload.getAvailableQty()).isEqualTo(15);
        assertThat(reload.getVersion()).isEqualTo(1L);

    }

    @Test
    void decreasesStockToZero() {
        Product product = productRepository.saveAndFlush(new Product("Mouse", new BigDecimal("19.99"), 3));

        MvcTestResult result = patchStock(product.getId(), """
                    {"delta": -3}
                """);

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.availableQty").isEqualTo(0);
    }

    @Test
    void rejectsDecreaseBelowZero() {
        Product product = productRepository.saveAndFlush(new Product("Mouse", new BigDecimal("19.99"), 3));

        MvcTestResult result = patchStock(product.getId(), """
                    {"delta": -4}
                """);

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(result).bodyJson().extractingPath("$.detail").asString()
                .contains(product.getId().toString());
        Product reload = productRepository.findById(product.getId()).orElseThrow();
        assertThat(reload.getAvailableQty()).isEqualTo(3);
        assertThat(reload.getVersion()).isEqualTo(0L);

    }

    @Test
    void returnsNotFoundWhenAdjustingUnknownProduct() {
        MvcTestResult result = patchStock(UUID.randomUUID(), """
                {"delta": 1}""");

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void rejectsMissingDelta() {
        Product product = productRepository.saveAndFlush(new Product("Keyboard", new BigDecimal("49.99"), 10));

        MvcTestResult result = patchStock(product.getId(), "{}");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

    private MvcTestResult patchStatus(UUID id, String body) {
        return mvc.patch().uri("/api/admin/products/{id}/status", id)
                .header(HttpHeaders.AUTHORIZATION, ADMIN_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    @Test
    void deactivatesProduct() {
        Product product = productRepository.saveAndFlush(new Product("Keyboard", new BigDecimal("49.99"), 10));

        MvcTestResult result = patchStatus(product.getId(), """
                {"active": false}
                """);

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.active").isEqualTo(false);
        assertThat(result).bodyJson().extractingPath("$.reservedQty").isEqualTo(0);
        Product reloaded = productRepository.findById(product.getId()).orElseThrow();
        assertThat(reloaded.isActive()).isFalse();
        assertThat(reloaded.getVersion()).isEqualTo(1L);
    }

    @Test
    void reactivatesProduct() {
        Product product = productRepository.saveAndFlush(new Product("Mouse", new BigDecimal("19.99"), 5));
        productRepository.updateActive(product.getId(), false);

        MvcTestResult result = patchStatus(product.getId(), """
                {"active": true}
                """);
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.active").isEqualTo(true);
    }

    @Test
    void returnsNotFoundWhenUpdatingStatusOfUnknownProduct() {
        MvcTestResult result = patchStatus(UUID.randomUUID(), """
                {"active": false}
                """);

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);

    }

    @Test
    void rejectsMissingActive() {
        Product product = productRepository.saveAndFlush(new Product("Keyboard", new BigDecimal("49.99"), 10));
        MvcTestResult result = patchStatus(product.getId(), "{}");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

}
