package io.arconia.dev.ui.modules.data.jpa.catalog;

import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;

/**
 * A test entity for the Spring Data JPA module, without a repository.
 */
@Entity(name = "ProductCategory")
public class Category {

    @Id
    Long id;

    String name;

    @OneToMany(mappedBy = "category")
    List<Product> products;

}
