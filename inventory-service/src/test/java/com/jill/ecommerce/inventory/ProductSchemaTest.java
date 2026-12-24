package com.jill.ecommerce.inventory;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ProductSchemaTest {

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void rejectsNegativeAvailableQuantity() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO products (name, price, available_qty) VALUES (?, ?, ?)",
                "Test product", new BigDecimal("10.00"), -1))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("chk_products_available_qty_non_negative");
    }
}
