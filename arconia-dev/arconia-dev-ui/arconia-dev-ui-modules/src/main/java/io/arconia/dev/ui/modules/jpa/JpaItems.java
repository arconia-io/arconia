package io.arconia.dev.ui.modules.jpa;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import jakarta.persistence.EntityManagerFactory;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.util.ClassUtils;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;

/**
 * What the card of the JPA module shows: the JPA provider, how the application has it manage
 * the database schema, and whether the entity manager stays open while the view is rendered.
 */
final class JpaItems {

    /**
     * How the database schema is managed when the application starts, under the names the JPA
     * specification and Hibernate give the setting. They are in the order Hibernate reads
     * them: it only follows its own when the one of the specification is not set.
     */
    private static final List<String> SCHEMA_SETTINGS = List.of("jakarta.persistence.schema-generation.database.action", "hibernate.hbm2ddl.auto");

    /**
     * What keeps the entity manager open while a web request is handled: the interceptor
     * Spring Boot registers, or the filter an application can register instead.
     */
    private static final List<String> OPEN_IN_VIEW_TYPES = List.of("org.springframework.orm.jpa.support.OpenEntityManagerInViewInterceptor",
            "org.springframework.orm.jpa.support.OpenEntityManagerInViewFilter");

    private static final String NO_SCHEMA_MANAGEMENT = "none";

    private final ConfigurableListableBeanFactory beanFactory;

    private final boolean hibernate;

    /**
     * Creates the items for the entity manager factories of the application, with whether
     * Hibernate is available as the JPA provider.
     */
    JpaItems(ConfigurableListableBeanFactory beanFactory, boolean hibernate) {
        this.beanFactory = beanFactory;
        this.hibernate = hibernate;
    }

    List<CardItem> items() {
        List<CardItem> items = new ArrayList<>();
        if (this.hibernate) {
            items.add(InfoItem.of("Provider", "Hibernate"));
        }
        entityManagerFactories().values().stream()
                .map(JpaItems::schemaManagement)
                .distinct()
                .forEach(setting -> items.add(InfoItem.code("Schema", setting)));
        if (isOpenInView()) {
            items.add(InfoItem.of("Open in view", "Enabled"));
        }
        return items;
    }

    /**
     * Whether the entity manager stays open while a web request is handled, including the view,
     * which Spring Boot does unless the application turns it off. The card only shows it when
     * it is on, since it lets the view run queries. The classes involved need Spring's web
     * support, which an application with JPA may not have.
     */
    private boolean isOpenInView() {
        for (String type : OPEN_IN_VIEW_TYPES) {
            try {
                if (this.beanFactory.getBeanNamesForType(ClassUtils.forName(type, this.beanFactory.getBeanClassLoader()), false, false).length > 0) {
                    return true;
                }
            } catch (ClassNotFoundException | LinkageError ex) {
                // Not a web application.
            }
        }
        return false;
    }

    /**
     * What the provider does to the schema when the application starts. When nothing is
     * configured, it does nothing, and the card shows that as {@code none}. Spring Boot leaves
     * the setting out in that case, as it does by default for a database that is not embedded.
     */
    private static String schemaManagement(EntityManagerFactory entityManagerFactory) {
        Map<String, Object> properties = entityManagerFactory.getProperties();
        return SCHEMA_SETTINGS.stream()
                .map(properties::get)
                .filter(value -> value != null && !value.toString().isBlank())
                .map(Object::toString)
                .findFirst()
                .orElse(NO_SCHEMA_MANAGEMENT);
    }

    /**
     * The entity manager factories of the application by bean name, sorted by name.
     */
    private Map<String, EntityManagerFactory> entityManagerFactories() {
        return new TreeMap<>(this.beanFactory.getBeansOfType(EntityManagerFactory.class, false, false));
    }

}
