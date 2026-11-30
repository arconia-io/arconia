package io.arconia.dev.ui.modules.data.jpa.catalog;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/**
 * A test repository for the Spring Data JPA module.
 */
public interface ProductRepository extends JpaRepository<Product, Long> {

    List<Product> findByDisplayName(String displayName);

    @Query("""
            select p from Product p
            where p.price < :price
            """)
    List<Product> findCheaperThan(BigDecimal price);

}
