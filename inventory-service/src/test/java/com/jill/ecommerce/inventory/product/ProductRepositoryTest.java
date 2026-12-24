package com.jill.ecommerce.inventory.product;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.jill.ecommerce.inventory.TestcontainersConfiguration;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
public class ProductRepositoryTest {

    @Autowired
    ProductRepository productRepository;

    @Test
    void savesProductWithGeneratedFields() {
        Product product = new Product("computer", new BigDecimal("49.99"), 1);
        Product saved = productRepository.saveAndFlush(product);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getVersion()).isEqualTo(0L);
        assertThat(saved.isActive()).isTrue();
        assertThat(saved.getReservedQty()).isZero();
    }

    @Test
    void findByActiveTrueExcludesInactiveProducts() {
        Product active = new Product("a", new BigDecimal("10.00"), 2);
        Product inactive = new Product("b", new BigDecimal("20.00"), 5);
        Product savedActive = productRepository.saveAndFlush(active);
        Product savedInactive = productRepository.saveAndFlush(inactive);

        savedInactive.deactivate();
        savedInactive = productRepository.saveAndFlush(savedInactive);

        List<Product> find = productRepository.findByActiveTrue();
        assertThat(find).extracting(Product::getId).contains(savedActive.getId()).doesNotContain(savedInactive.getId());

    }

}
