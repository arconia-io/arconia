package io.arconia.dev.ui.modules.data.redis.sessions;

import java.util.List;

import org.springframework.data.repository.CrudRepository;

/**
 * A test repository for the Spring Data Redis module.
 */
public interface CartRepository extends CrudRepository<Cart, String> {

    List<Cart> findByCustomer(String customer);

}
