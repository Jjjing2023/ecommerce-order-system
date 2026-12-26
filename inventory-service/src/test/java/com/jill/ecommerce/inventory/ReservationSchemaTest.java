package com.jill.ecommerce.inventory;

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
class ReservationSchemaTest {

    private static final String INSERT_RESERVATION = "INSERT INTO reservations (order_id, status) VALUES (?, ?)";

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void rejectsDuplicatedOrderId() {
        UUID orderId = UUID.randomUUID();
        jdbcTemplate.update(INSERT_RESERVATION, orderId, "RESERVED");

        assertThatThrownBy(() -> jdbcTemplate.update(
                INSERT_RESERVATION,
                orderId, "RESERVED")).isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_reservations_order_id");
    }

}
