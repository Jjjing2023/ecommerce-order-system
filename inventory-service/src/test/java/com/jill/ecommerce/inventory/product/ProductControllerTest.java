package com.jill.ecommerce.inventory.product;

import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.inventory.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
public class ProductControllerTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ProductRepository productRepository;

    @Test
    void listsOnlyActiveProductsWithPublicFields() {
        Product active = productRepository.saveAndFlush(new Product("Keyboard", new BigDecimal("10"), 10));
        Product inactive = productRepository.saveAndFlush(new Product("Old", new BigDecimal("20"), 5));

        inactive.deactivate();
        inactive = productRepository.saveAndFlush(inactive);

        MvcTestResult result = mvc.get().uri("/api/products").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson()
                .extractingPath("$[*].id").asArray()
                .contains(active.getId().toString())
                .doesNotContain(inactive.getId().toString());
        assertThat(result).bodyJson().extractingPath("$[*].reservedQty").asArray().isEmpty();
        assertThat(result).bodyJson().extractingPath("$[*].version").asArray().isEmpty();
    }

}
