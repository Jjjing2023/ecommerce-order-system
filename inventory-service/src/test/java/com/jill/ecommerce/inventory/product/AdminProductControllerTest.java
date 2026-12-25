package com.jill.ecommerce.inventory.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.inventory.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
public class AdminProductControllerTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ProductRepository productRepository;

    @Test
    void createActiveProduct() {
        MvcTestResult result = mvc.post().uri("/api/admin/products")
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
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(400);
        assertThat(productRepository.count()).isEqualTo(countBefore);

    }

}
