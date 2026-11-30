package io.arconia.dev.ui.modules.data.redis.sessions;

import org.springframework.data.annotation.Id;
import org.springframework.data.redis.core.RedisHash;
import org.springframework.data.redis.core.index.Indexed;

/**
 * A test entity for the Spring Data Redis module.
 */
@RedisHash(value = "carts", timeToLive = 3600)
public class Cart {

    @Id
    String id;

    @Indexed
    String customer;

    Integer items;

}
