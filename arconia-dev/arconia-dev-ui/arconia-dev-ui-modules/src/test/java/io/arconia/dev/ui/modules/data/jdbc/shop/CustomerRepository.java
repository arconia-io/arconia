package io.arconia.dev.ui.modules.data.jdbc.shop;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;

/**
 * A test repository for the Spring Data modules.
 */
public interface CustomerRepository extends ListCrudRepository<Customer, Long> {

    List<Customer> findByFullName(String fullName);

    @Query("select * from customers where email_address = :email")
    Optional<Customer> findByEmail(String email);

}
