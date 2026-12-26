package com.jill.ecommerce.inventory.product;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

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
        return AdminProductResponse.from(
                productRepository.saveAndFlush(new Product(request.name(), request.price(), request.availableQty())));

    }

    @Transactional
    public AdminProductResponse updateProduct(UUID id, UpdateProductRequest request) {
        Product product = productRepository.findById(id).orElseThrow(() -> new ProductNotFoundException(id));
        product.updateDetails(request.name(), request.price());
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
        return AdminProductResponse.from(product);
    }

    @Transactional
    public AdminProductResponse updateStatus(UUID id, boolean active) {
        int affectedRows = productRepository.updateActive(id, active);
        if (affectedRows == 0) {
            throw new ProductNotFoundException(id);
        }
        Product product = productRepository.findById(id).orElseThrow();
        return AdminProductResponse.from(product);
    }
}
