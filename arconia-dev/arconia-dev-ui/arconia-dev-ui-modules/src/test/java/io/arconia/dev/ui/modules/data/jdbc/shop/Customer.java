package io.arconia.dev.ui.modules.data.jdbc.shop;

import java.util.List;
import java.util.Set;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Embedded;
import org.springframework.data.relational.core.mapping.MappedCollection;
import org.springframework.data.relational.core.mapping.Table;

/**
 * A test entity for the Spring Data modules, the root of an aggregate.
 */
@Table("customers")
public class Customer {

    @Id
    Long id;

    String fullName;

    @Column("email_address")
    String email;

    byte[] photo;

    List<String> tags;

    @Embedded.Nullable(prefix = "address_")
    Address address;

    @MappedCollection(idColumn = "customer_id")
    Set<Purchase> purchases;

    /**
     * Stored in the table of the customer.
     */
    public record Address(String street, String city) {}

}
