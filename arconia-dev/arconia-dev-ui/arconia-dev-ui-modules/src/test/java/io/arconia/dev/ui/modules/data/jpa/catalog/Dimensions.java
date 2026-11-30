package io.arconia.dev.ui.modules.data.jpa.catalog;

import jakarta.persistence.Embeddable;

/**
 * A value embedded in a test entity for the Spring Data JPA module.
 */
@Embeddable
public class Dimensions {

    Integer width;

    Integer height;

}
