package com.jill.ecommerce.auth.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.auth.TestcontainersConfiguration;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class UserRepositoryTest {

    @Autowired
    UserRepository userRepository;

    @Autowired
    EntityManager entityManager;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void savesUserAndFindsItByEmail() {
        userRepository.saveAndFlush(new User("alice@example.com", "hash", Role.CUSTOMER));
        entityManager.clear();

        User found = userRepository.findByEmail("alice@example.com").orElseThrow();

        assertThat(found.getId()).isNotNull();
        assertThat(found.getPasswordHash()).isEqualTo("hash");
        assertThat(found.getRole()).isEqualTo(Role.CUSTOMER);
        assertThat(found.getCreatedAt()).isNotNull();
    }

    @Test
    void storesAddressAndPhoneEncryptedAndReadsThemDecrypted() {
        User user = new User("grace@example.com", "hash", Role.CUSTOMER);
        user.updateDeliveryInfo("1 Main St", "555-0100");
        userRepository.saveAndFlush(user);
        entityManager.clear();

        String storedAddress = jdbcTemplate.queryForObject(
                "SELECT address_encrypted FROM users WHERE email = ?", String.class, "grace@example.com");
        String storedPhone = jdbcTemplate.queryForObject(
                "SELECT phone_encrypted FROM users WHERE email = ?", String.class, "grace@example.com");
        assertThat(storedAddress).isNotEqualTo("1 Main St").doesNotContain("Main");
        assertThat(storedPhone).isNotEqualTo("555-0100").doesNotContain("555");

        User found = userRepository.findByEmail("grace@example.com").orElseThrow();
        assertThat(found.getAddress()).isEqualTo("1 Main St");
        assertThat(found.getPhone()).isEqualTo("555-0100");
    }

}
