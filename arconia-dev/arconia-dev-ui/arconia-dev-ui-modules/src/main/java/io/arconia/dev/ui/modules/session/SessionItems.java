package io.arconia.dev.ui.modules.session;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.session.autoconfigure.SessionTimeout;
import org.springframework.boot.session.data.redis.autoconfigure.SessionDataRedisProperties;
import org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionProperties;
import org.springframework.session.SessionRepository;
import org.springframework.util.ClassUtils;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;

/**
 * What the card of the Spring Session module shows: where the application keeps its HTTP
 * sessions, whichever store that is, and for how long.
 * <p>
 * The location of the sessions in the store is shown when Spring Boot set up Spring Session,
 * from its properties. An application can set it up itself, and then only the store is shown.
 */
final class SessionItems {

    /**
     * The name of the bean Spring Boot uses to apply its properties to the session repository.
     * It is present when Spring Boot set up Spring Session and absent when the application did.
     */
    private static final String SPRING_BOOT_CUSTOMIZER = "springBootSessionRepositoryCustomizer";

    private static final String TIMEOUT_TYPE = "org.springframework.boot.session.autoconfigure.SessionTimeout";

    private static final String REDIS_PROPERTIES_TYPE = "org.springframework.boot.session.data.redis.autoconfigure.SessionDataRedisProperties";

    private static final String JDBC_PROPERTIES_TYPE = "org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionProperties";

    /**
     * The stores this module knows by name, matched by a part of the name of their session
     * repository.
     */
    private static final List<Store> STORES = List.of(new Store("Redis", "Redis"), new Store("Jdbc", "JDBC"),
            new Store("Hazelcast", "Hazelcast"), new Store("Mongo", "MongoDB"), new Store("MapSession", "Memory"));

    private final ConfigurableListableBeanFactory beanFactory;

    SessionItems(ConfigurableListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    List<CardItem> items() {
        ClassLoader classLoader = this.beanFactory.getBeanClassLoader();
        List<CardItem> items = new ArrayList<>();
        SessionRepository<?> repository = this.beanFactory.getBeanProvider(SessionRepository.class).getIfUnique();
        String repositoryType = (repository != null) ? ClassUtils.getUserClass(repository).getSimpleName() : "";
        String store = store(repositoryType);
        if (!store.isEmpty()) {
            items.add(InfoItem.of("Store", store));
        }
        // What Spring Boot resolved from its properties only applies to the sessions when
        // Spring Boot applied it to the session repository.
        if (this.beanFactory.containsBean(SPRING_BOOT_CUSTOMIZER)) {
            if (ClassUtils.isPresent(TIMEOUT_TYPE, classLoader)) {
                Duration timeout = BootTimeout.of(this.beanFactory);
                if (timeout != null) {
                    items.add(InfoItem.of("Timeout", readable(timeout)));
                }
            }
            if (store.equals("Redis") && ClassUtils.isPresent(REDIS_PROPERTIES_TYPE, classLoader)) {
                // Only the indexed repository can find the sessions of a user.
                items.add(InfoItem.of("Repository type", repositoryType.contains("Indexed") ? "Indexed" : "Default"));
                RedisStore.add(items, this.beanFactory);
            } else if (store.equals("JDBC") && ClassUtils.isPresent(JDBC_PROPERTIES_TYPE, classLoader)) {
                JdbcStore.add(items, this.beanFactory);
            }
        }
        return items;
    }

    /**
     * The store of a session repository, by its name when this module knows it, or else the
     * name of the repository itself.
     */
    private static String store(String repositoryType) {
        for (Store known : STORES) {
            if (repositoryType.contains(known.marker())) {
                return known.name();
            }
        }
        return repositoryType;
    }

    /**
     * A duration in a developer's terms, in the largest unit that expresses it as a whole
     * number.
     */
    static String readable(Duration duration) {
        long seconds = duration.toSeconds();
        if (seconds != 0 && seconds % 3600 == 0) {
            return counted(seconds / 3600, "hour");
        }
        if (seconds != 0 && seconds % 60 == 0) {
            return counted(seconds / 60, "minute");
        }
        return counted(seconds, "second");
    }

    private static String counted(long number, String unit) {
        return "%d %s%s".formatted(number, unit, (number == 1) ? "" : "s");
    }

    /**
     * Turns a setting written in capitals with underscores into readable text: On save.
     */
    private static String readable(Enum<?> setting) {
        String name = setting.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        return name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
    }

    /**
     * A store this module knows by name.
     *
     * @param marker a part of the name of its session repository
     * @param name its display name on the card
     */
    private record Store(String marker, String name) {
    }

    /**
     * The timeout Spring Boot resolved for the sessions, from the properties of Spring Session
     * or else those of the web server, or the one the application supplies. It is in a separate
     * class so that the module works without the session support of Spring Boot.
     */
    private static final class BootTimeout {

        static @Nullable Duration of(ConfigurableListableBeanFactory beanFactory) {
            SessionTimeout timeout = beanFactory.getBeanProvider(SessionTimeout.class).getIfUnique();
            return (timeout != null) ? timeout.getTimeout() : null;
        }

    }

    /**
     * The location of the sessions in Redis, in a separate class so that the module works
     * without the Redis store.
     */
    private static final class RedisStore {

        static void add(List<CardItem> items, ConfigurableListableBeanFactory beanFactory) {
            SessionDataRedisProperties properties = beanFactory.getBeanProvider(SessionDataRedisProperties.class).getIfUnique();
            if (properties != null) {
                items.add(InfoItem.code("Namespace", properties.getNamespace()));
                items.add(InfoItem.of("Flush mode", readable(properties.getFlushMode())));
            }
        }

    }

    /**
     * The location of the sessions in the database, in a separate class so that the module
     * works without the JDBC store.
     */
    private static final class JdbcStore {

        static void add(List<CardItem> items, ConfigurableListableBeanFactory beanFactory) {
            JdbcSessionProperties properties = beanFactory.getBeanProvider(JdbcSessionProperties.class).getIfUnique();
            if (properties != null) {
                items.add(InfoItem.code("Table", properties.getTableName()));
                items.add(InfoItem.of("Flush mode", readable(properties.getFlushMode())));
            }
        }

    }

}
