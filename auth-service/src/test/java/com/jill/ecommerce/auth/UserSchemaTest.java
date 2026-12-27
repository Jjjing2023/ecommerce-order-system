package com.jill.ecommerce.auth;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
public class UserSchemaTest {

    private static final String INSERT_USER = "INSERT INTO users (email, password_hash) VALUES (?, ?)";

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void rejectsDuplicatedEmail() {
        jdbcTemplate.update(INSERT_USER, "alice@example.com", "hash");

        assertThatThrownBy(() -> jdbcTemplate.update(INSERT_USER, "alice@example.com", "hash"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uq_users_email");
    }

}
