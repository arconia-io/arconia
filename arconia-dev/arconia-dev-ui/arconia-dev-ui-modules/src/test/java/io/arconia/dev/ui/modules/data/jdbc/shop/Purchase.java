package io.arconia.dev.ui.modules.data.jdbc.shop;

import org.springframework.data.annotation.Id;

/**
 * A test entity for the Spring Data modules, which belongs to a {@link Customer}.
 */
public class Purchase {

    @Id
    Long id;

    String product;

}
