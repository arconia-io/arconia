package io.arconia.dev.ui.modules.data.jpa.catalog;

import java.math.BigDecimal;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A test entity for the Spring Data JPA module.
 */
@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue
    Long id;

    String displayName;

    @Column(name = "unit_price")
    BigDecimal price;

    @ManyToOne
    Category category;

    @Embedded
    Dimensions dimensions;

    @ElementCollection
    List<String> tags;

    byte[] photo;

}
