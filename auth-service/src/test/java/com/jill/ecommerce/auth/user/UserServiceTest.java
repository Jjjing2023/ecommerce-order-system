package com.jill.ecommerce.auth.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.auth.TestcontainersConfiguration;

@SpringBootTest
@Transactional
@Import(TestcontainersConfiguration.class)
public class UserServiceTest {

    @Autowired
    UserService userService;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    UserRepository userRepository;

    @Test
    void registersCustomerWithNormalizedEmailAndHashedPassword() {
        UserResponse response = userService.register(new RegisterRequest("  Alice@Example.com ", "password123", "1 Main St", "555-0100"));

        assertThat(response.email()).isEqualTo("alice@example.com");
        assertThat(response.role()).isEqualTo(Role.CUSTOMER);

        User saved = userRepository.findByEmail("alice@example.com").orElseThrow();
        assertThat(saved.getPasswordHash()).isNotEqualTo("password123");
        assertThat(passwordEncoder.matches("password123", saved.getPasswordHash())).isTrue();
    }

    @Test
    void rejectsEmailThatIsAlreadyRegistered() {
        userService.register(new RegisterRequest("bob@example.com", "password123", "1 Main St", "555-0100"));

        assertThatThrownBy(() -> userService.register(new RegisterRequest("BOB@example.com", "password456", "1 Main St", "555-0100")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

}
