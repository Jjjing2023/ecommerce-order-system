package com.jill.ecommerce.auth.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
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

}
