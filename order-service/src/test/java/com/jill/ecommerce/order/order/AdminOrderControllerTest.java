package com.jill.ecommerce.order.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.jill.ecommerce.order.TestcontainersConfiguration;
import com.jill.ecommerce.order.inventory.InventoryClient;
import com.jill.ecommerce.order.security.TestTokens;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminOrderControllerTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    OrderRepository orderRepository;

    @MockitoBean
    InventoryClient inventoryClient;

    @Test
    void adminSeesOrdersOfAllCustomers() {
        UUID customerId = UUID.randomUUID();
        Order order = orderRepository.saveAndFlush(new Order(customerId, "key-1", "tok_success"));

        MvcTestResult result = mvc.get().uri("/api/admin/orders")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(UUID.randomUUID(), "ADMIN"))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$[0].id").isEqualTo(order.getId().toString());
        assertThat(result).bodyJson().extractingPath("$[0].customerId").isEqualTo(customerId.toString());
    }

    @Test
    void customerCannotSeeAdminOrderList() {
        MvcTestResult result = mvc.get().uri("/api/admin/orders")
                .header(HttpHeaders.AUTHORIZATION, TestTokens.bearer(UUID.randomUUID(), "CUSTOMER"))
                .exchange();

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
    }
}
