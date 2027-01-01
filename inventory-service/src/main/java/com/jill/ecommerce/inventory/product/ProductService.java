package com.jill.ecommerce.inventory.product;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> listActiveProducts() {
        return productRepository.findByActiveTrue().stream()
                .map(ProductResponse::from)
                .toList();
    }

    @Transactional
    public AdminProductResponse createProduct(CreateProductRequest request) {
        Product product = productRepository
                .saveAndFlush(new Product(request.name(), request.price(), request.availableQty()));
        log.info("Product {} created with price {} and available qty {}", product.getId(), product.getPrice(),
                product.getAvailableQty());
        return AdminProductResponse.from(product);
    }

    @Transactional
    public AdminProductResponse updateProduct(UUID id, UpdateProductRequest request) {
        Product product = productRepository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
        product.updateDetails(request.name(), request.price());
        log.info("Product {} updated: price {}", id, request.price());
        return AdminProductResponse.from(product);
    }

    @Transactional
    public AdminProductResponse adjustStock(UUID id, int delta) {
        int rowsAffected = productRepository.adjustAvailableQty(id, delta);
        if (rowsAffected == 0) {
            if (productRepository.existsById(id)) {
                throw new InsufficientStockException(id);
            }
            throw new ProductNotFoundException(id);

        }
        Product product = productRepository.findById(id).orElseThrow();
        log.info("Product {} adjusted by {}; available qty now {}", id, delta, product.getAvailableQty());
        return AdminProductResponse.from(product);
    }

    @Transactional
    public AdminProductResponse updateStatus(UUID id, boolean active) {
        int affectedRows = productRepository.updateActive(id, active);
        if (affectedRows == 0) {
            throw new ProductNotFoundException(id);
        }
        Product product = productRepository.findById(id).orElseThrow();
        log.info("Product {} {}", id, active ? "Activated" : "Deactivated");
        return AdminProductResponse.from(product);
    }
}
