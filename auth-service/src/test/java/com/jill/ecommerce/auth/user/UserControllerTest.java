package com.jill.ecommerce.auth.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.auth.TestcontainersConfiguration;
import com.jill.ecommerce.auth.security.TokenService;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
public class UserControllerTest {
    @Autowired
    MockMvcTester mvc;

    @Autowired
    UserService userService;

    @Autowired
    UserRepository userRepository;

    @Autowired
    TokenService tokenService;

    @Test
    void returnsOwnProfileForValidToken() {
        UserResponse registered = userService
                .register(new RegisterRequest("erin@example.com", "password123", "1 Main St", "555-0100"));
        String token = tokenService.issueToken(userRepository.findById(registered.id()).orElseThrow());

        MvcTestResult result = mvc.get().uri("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(registered.id().toString());
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("erin@example.com");
        assertThat(result).bodyJson().extractingPath("$.address").isEqualTo("1 Main St");
        assertThat(result).bodyJson().extractingPath("$.phone").isEqualTo("555-0100");
    }

    @Test
    void rejectsRequestWithoutToken() {
        MvcTestResult result = mvc.get().uri("/api/users/me").exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsTamperedToken() {
        UserResponse registered = userService
                .register(new RegisterRequest("frank@example.com", "password123", "1 Main St", "555-0100"));
        String token = tokenService.issueToken(userRepository.findById(registered.id()).orElseThrow());
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");

        MvcTestResult result = mvc.get().uri("/api/users/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    }

}
