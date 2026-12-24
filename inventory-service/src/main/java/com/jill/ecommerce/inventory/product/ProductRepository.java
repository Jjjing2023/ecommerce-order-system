package com.jill.ecommerce.inventory.product;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, UUID> {

    public List<Product> findByActiveTrue();

}
