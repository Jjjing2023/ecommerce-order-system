package com.jill.ecommerce.auth.user;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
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

    @Autowired
    JwtDecoder jwtDecoder;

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
        userService.register(new RegisterRequest("bob@example.com", "password123", "1 Main St", "555-0100"));

        MvcTestResult result = postRegister("bob@example.com", "password456");

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void logsInAndReturnsSignedTokenWithUserIdAndRole() throws Exception {
        UserResponse user = userService
                .register(new RegisterRequest("carol@example.com", "password123", "1 Main St", "555-0100"));

        MvcTestResult result = postLogin("Carol@Example.com", "password123");

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.expiresInSeconds").isEqualTo(600);
        String token = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
        Jwt jwt = jwtDecoder.decode(token);
        assertThat(jwt.getSubject()).isEqualTo(user.id().toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("CUSTOMER");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(10));
    }

    @Test
    void rejectsWrongPasswordAndUnknownEmailWithSameResponse() {
        userService.register(new RegisterRequest("dave@example.com", "password123", "1 Main St", "555-0100"));

        MvcTestResult wrongPassword = postLogin("dave@example.com", "wrong-password");
        MvcTestResult unknownEmail = postLogin("nobody@example.com", "password123");

        assertThat(wrongPassword).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(unknownEmail).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(wrongPassword).bodyJson().extractingPath("$.detail").isEqualTo("Invalid email or password");
        assertThat(unknownEmail).bodyJson().extractingPath("$.detail").isEqualTo("Invalid email or password");
    }

    @Test
    void seededAdminCanLogInWithAdminRole() throws Exception {
        MvcTestResult result = postLogin("admin@example.com", "admin-password");

        assertThat(result).hasStatus(HttpStatus.OK);
        String token = JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
        assertThat(jwtDecoder.decode(token).getClaimAsString("role")).isEqualTo("ADMIN");
    }

    @Test
    void logoutReturnsNoContentForAuthenticatedUser() throws Exception {
        userService.register(new RegisterRequest("ivy@example.com", "password123", "1 Main St", "555-0100"));
        String token = JsonPath.read(postLogin("ivy@example.com", "password123").getResponse().getContentAsString(),
                "$.accessToken");

        MvcTestResult result = mvc.post().uri("/api/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
    }

    private MvcTestResult postRegister(String email, String password) {
        return mvc.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s", "address": "1 Main St", "phone": "555-0100"}
                        """.formatted(email, password))
                .exchange();
    }

    private MvcTestResult postLogin(String email, String password) {
        return mvc.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "%s", "password": "%s"}
                        """.formatted(email, password))
                .exchange();
    }

}
