package com.jill.ecommerce.inventory.product;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<Product, UUID> {

    public List<Product> findByActiveTrue();

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Product p
            SET p.availableQty = p.availableQty + :delta,
            p.version = p.version + 1,
            p.updatedAt = CURRENT_TIMESTAMP
            WHERE p.id = :id AND p.availableQty + :delta >=0
            """)
    int adjustAvailableQty(@Param("id") UUID id, @Param("delta") int delta);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
                UPDATE Product p
                SET p.active = :active,
                p.version = p.version +1,
                p.updatedAt = CURRENT_TIMESTAMP
                WHERE p.id = :id
            """)
    int updateActive(@Param("id") UUID id, @Param("active") boolean active);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
                UPDATE Product p
                SET p.availableQty = p.availableQty - :qty,
                p.reservedQty = p.reservedQty + :qty,
                p.version = p.version +1,
                p.updatedAt = CURRENT_TIMESTAMP
                WHERE p.id = :id AND p.active = true AND p.availableQty >= :qty
            """)
    int reserveStock(@Param("id") UUID id, @Param("qty") int qty);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Product p
            SET p.reservedQty = p.reservedQty - :qty,
                p.version = p.version + 1,
                p.updatedAt = CURRENT_TIMESTAMP
            WHERE p.id = :id AND p.reservedQty >= :qty
            """)
    int confirmReservedStock(@Param("id") UUID id, @Param("qty") int qty);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE Product p
            SET p.availableQty = p.availableQty + :qty,
                p.reservedQty = p.reservedQty - :qty,
                p.version = p.version + 1,
                p.updatedAt = CURRENT_TIMESTAMP
            WHERE p.id = :id AND p.reservedQty >= :qty
            """)
    int releaseReservedStock(@Param("id") UUID id, @Param("qty") int qty);
}
