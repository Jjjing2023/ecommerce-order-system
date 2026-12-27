package com.jill.ecommerce.auth.user;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.auth.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
public class AuthControllerTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    UserService userService;

    @Test
    void registersAndReturnsCreatedWithoutPasswordHash() {
        MvcTestResult result = postRegister("alice@example.com", "password123");

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("alice@example.com");
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("CUSTOMER");
        assertThat(result).bodyJson().doesNotHavePath("$.passwordHash");
    }

    @Test
    void rejectsInvalidEmail() {
        MvcTestResult result = postRegister("not-an-email", "password123");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void returnsConflictWhenEmailAlreadyRegistered() {
        userService.register(new RegisterRequest("bob@example.com", "password123"));

        MvcTestResult result = postRegister("bob@example.com", "password456");

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
    }

    private MvcTestResult postRegister(String email, String password) {
        return mvc.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}
                        """.formatted(email, password))
                .exchange();
    }

}
