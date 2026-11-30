package io.arconia.dev.ui.modules.jpa;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

import io.arconia.core.annotations.Internal;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.PluralAttribute;
import jakarta.persistence.metamodel.SingularAttribute;
import jakarta.persistence.metamodel.Type;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.util.ClassUtils;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The page that lists the JPA entities of the application, each with its table and its
 * identifier. The JPA module uses it as is, and the Spring Data JPA module adds the repository
 * that manages each entity, if any.
 * <p>
 * The entities and their attributes come from the JPA metamodel. Table and column names are not
 * part of it. They come from Hibernate when it is the provider, as it resolved them, and are
 * left out with another provider.
 */
@Internal
public final class JpaEntitiesPage {

    private final ConfigurableListableBeanFactory beanFactory;

    private final @Nullable Supplier<Map<Class<?>, Class<?>>> repositories;

    /**
     * Creates the page for the entities of the entity manager factories of the application.
     * With a supplier of the repositories by entity, each entity shows the interface of its
     * repository, if it has one. Without it, the page has no repository column, since JPA
     * itself knows nothing about repositories.
     */
    public JpaEntitiesPage(ConfigurableListableBeanFactory beanFactory, @Nullable Supplier<Map<Class<?>, Class<?>>> repositories) {
        this.beanFactory = beanFactory;
        this.repositories = repositories;
    }

    /**
     * The page, as a module adds it.
     */
    public TablePage page() {
        return TablePage.builder()
                .id("entities")
                .title("Entities")
                .icon("table-2")
                .columns((this.repositories != null) ? List.of("Entity", "Table", "Identifier", "Repository") : List.of("Entity", "Table", "Identifier"))
                .rows(this::rows)
                .build();
    }

    /**
     * How many entities the page lists.
     */
    public int count() {
        return entityManagerFactories().values().stream()
                .mapToInt(entityManagerFactory -> entityManagerFactory.getMetamodel().getEntities().size())
                .sum();
    }

    /**
     * The entity manager factories of the application by bean name, sorted by name.
     */
    private Map<String, EntityManagerFactory> entityManagerFactories() {
        return new TreeMap<>(this.beanFactory.getBeansOfType(EntityManagerFactory.class, false, false));
    }

    private List<TableRow> rows() {
        Map<Class<?>, Class<?>> repositoriesByEntity = (this.repositories != null) ? this.repositories.get() : null;
        Map<String, EntityManagerFactory> factories = entityManagerFactories();
        boolean hibernate = ClassUtils.isPresent(HibernateMappings.SESSION_FACTORY_TYPE, this.beanFactory.getBeanClassLoader());
        // The entities of every factory, sorted by name.
        List<Mapped> mapped = new ArrayList<>();
        factories.forEach((factoryName, entityManagerFactory) -> {
            HibernateMappings mappings = hibernate ? HibernateMappings.of(entityManagerFactory) : null;
            entityManagerFactory.getMetamodel().getEntities().forEach(entity -> mapped.add(new Mapped(factoryName, mappings, entity)));
        });
        mapped.sort(Comparator.comparing(entity -> ClassUtils.getShortName(entity.entity().getJavaType()), String.CASE_INSENSITIVE_ORDER));
        List<TableRow> rows = new ArrayList<>();
        for (Mapped each : mapped) {
            String factoryName = each.factory();
            HibernateMappings mappings = each.mappings();
            EntityType<?> entity = each.entity();
            Class<?> type = entity.getJavaType();
            Class<?> repository = (repositoriesByEntity != null) ? repositoriesByEntity.get(type) : null;
            String table = (mappings != null) ? mappings.table(type) : null;
            List<InfoItem> details = new ArrayList<>();
            details.add(InfoItem.code("Class", type.getName()));
            if (!entity.getName().equals(type.getSimpleName())) {
                details.add(InfoItem.code("Entity name", entity.getName()));
            }
            details.add(InfoItem.code("Properties", properties(entity, mappings)));
            if (factories.size() > 1) {
                details.add(InfoItem.code("Entity manager factory", factoryName));
            }
            rows.add(TableRow.builder()
                    .id((factories.size() > 1) ? factoryName + " " + type.getName() : type.getName())
                    .cells(cells(ClassUtils.getShortName(type), (table != null) ? table : "", identifier(entity),
                            (repositoriesByEntity != null) ? ((repository != null) ? ClassUtils.getShortName(repository) : "") : null))
                    .details(details)
                    .build());
        }
        return rows;
    }

    /**
     * An entity, with the factory that manages it and what Hibernate knows about where it is
     * stored, when Hibernate is the provider.
     */
    private record Mapped(String factory, @Nullable HibernateMappings mappings, EntityType<?> entity) {
    }

    /**
     * The texts of the cells of a row, with the repository last when the page shows it.
     */
    private static List<TableCell> cells(String entity, String table, String identifier, @Nullable String repository) {
        List<TableCell> cells = new ArrayList<>(List.of(TableCell.text(entity), TableCell.text(table), TableCell.text(identifier)));
        if (repository != null) {
            cells.add(TableCell.text(repository));
        }
        return cells;
    }

    /**
     * The attributes that identify an entity. A composite identifier has several.
     */
    private static String identifier(EntityType<?> entity) {
        return String.join(", ", entity.getAttributes().stream()
                .filter(attribute -> attribute instanceof SingularAttribute<?, ?> singular && singular.isId())
                .map(Attribute::getName)
                .sorted()
                .toList());
    }

    /**
     * The attributes of an entity, its identifier first, each with its column or the entities
     * it refers to, and its type.
     */
    private static List<String> properties(EntityType<?> entity, @Nullable HibernateMappings mappings) {
        return entity.getAttributes().stream()
                .sorted(Comparator.comparing((Attribute<?, ?> attribute) -> !(attribute instanceof SingularAttribute<?, ?> singular && singular.isId()))
                        .thenComparing(Attribute::getName))
                .map(attribute -> described(entity, attribute, mappings))
                .toList();
    }

    private static String described(EntityType<?> entity, Attribute<?, ?> attribute, @Nullable HibernateMappings mappings) {
        String name = attribute.getName();
        if (attribute instanceof PluralAttribute<?, ?, ?> plural) {
            String element = ClassUtils.getShortName(plural.getElementType().getJavaType());
            // A collection of plain values is shown by its type, like a property stored in a
            // column. A collection of entities is shown by the entities it refers to.
            if (plural.getElementType().getPersistenceType() == Type.PersistenceType.BASIC) {
                return "%s (%s<%s>)".formatted(name, ClassUtils.getShortName(plural.getJavaType()), element);
            }
            return "%s: many %s".formatted(name, element);
        }
        String type = ClassUtils.getShortName(attribute.getJavaType());
        String columns = (mappings != null) ? String.join(", ", mappings.columns(entity.getJavaType(), name)) : "";
        return switch (attribute.getPersistentAttributeType()) {
            case EMBEDDED -> "%s: embedded %s".formatted(name, type);
            case MANY_TO_ONE, ONE_TO_ONE -> columns.isEmpty() ? "%s: one %s".formatted(name, type) : "%s: one %s (%s)".formatted(name, type, columns);
            default -> columns.isEmpty() ? "%s (%s)".formatted(name, type) : "%s: %s (%s)".formatted(name, columns, type);
        };
    }

}
