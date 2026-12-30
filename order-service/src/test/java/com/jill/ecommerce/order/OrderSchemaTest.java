package com.jill.ecommerce.order;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
public class OrderSchemaTest {

    private static final String INSERT_ORDER = "INSERT INTO orders (customer_id, idempotency_key, payment_token, status) VALUES (?, ?, 'tok_success', ?)";

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void rejectsDuplicatedIdempotencyKeyForSameCustomer() {
        UUID customerId = UUID.randomUUID();
        jdbcTemplate.update(INSERT_ORDER, customerId, "key-1", "CREATED");

        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_ORDER, customerId, "key-1", "CREATED"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_orders_customer_idempotency_key");
    }
}
