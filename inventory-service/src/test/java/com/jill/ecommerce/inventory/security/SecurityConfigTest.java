package com.jill.ecommerce.inventory.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.jill.ecommerce.inventory.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public class SecurityConfigTest {

    private static final String NEW_PRODUCT = """
            {"name": "Keyboard", "price": "49.99", "availableQty": 10}
            """;
    @Autowired
    MockMvcTester mvc;

    @Test
    void rejectsAdminRequestWithoutToken() {
        MvcTestResult result = mvc.post().uri("/api/admin/products")
                .contentType(MediaType.APPLICATION_JSON)
                .content(NEW_PRODUCT)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsAdminRequestFromCustomer() {
        MvcTestResult result = mvc.post().uri("/api/admin/products")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer("CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(NEW_PRODUCT)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void rejectsExpiredToken() {
        String expired = TestTokens.bearer("ADMIN", Instant.now().minus(Duration.ofMinutes(5)));

        MvcTestResult result = mvc.post().uri("/api/admin/products")
                .header(HttpHeaders.AUTHORIZATION, expired)
                .contentType(MediaType.APPLICATION_JSON)
                .content(NEW_PRODUCT)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    }

}
