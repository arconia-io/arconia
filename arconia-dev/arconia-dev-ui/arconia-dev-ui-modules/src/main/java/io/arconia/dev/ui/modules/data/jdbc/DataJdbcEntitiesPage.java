package io.arconia.dev.ui.modules.data.jdbc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;

import org.springframework.data.relational.core.mapping.RelationalMappingContext;
import org.springframework.data.relational.core.mapping.RelationalPersistentEntity;
import org.springframework.data.relational.core.mapping.RelationalPersistentProperty;
import org.springframework.util.ClassUtils;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.data.commons.RepositoriesPage;

/**
 * The page of the Spring Data JDBC module that lists the entities Spring Data JDBC maps, each
 * with its table, its identifier, and the repository that manages it when it is an aggregate
 * root. Table and column names are as Spring Data JDBC resolved them, with the naming strategy
 * of the application applied.
 */
final class DataJdbcEntitiesPage {

    static final String QUERY_RESULT = "What a query of the application returns: it has no identifier and belongs to no aggregate, and is not stored in a table of its own.";

    private final RelationalMappingContext mappingContext;

    private final RepositoriesPage repositories;

    DataJdbcEntitiesPage(RelationalMappingContext mappingContext, RepositoriesPage repositories) {
        this.mappingContext = mappingContext;
        this.repositories = repositories;
    }

    TablePage page() {
        return TablePage.builder()
                .id("entities")
                .title("Entities")
                .icon("table-2")
                .columns("Entity", "Table", "Identifier", "Repository")
                .rows(this::rows)
                .build();
    }

    int count() {
        return listed(parts()).size();
    }

    private List<TableRow> rows() {
        Map<Class<?>, Class<?>> repositoriesByEntity = this.repositories.byEntity();
        Parts parts = parts();
        List<RelationalPersistentEntity<?>> entities = listed(parts);
        entities.sort(Comparator.comparing(entity -> ClassUtils.getShortName(entity.getType()), String.CASE_INSENSITIVE_ORDER));
        List<TableRow> rows = new ArrayList<>();
        for (RelationalPersistentEntity<?> entity : entities) {
            RelationalPersistentProperty id = entity.getIdProperty();
            Class<?> repository = repositoriesByEntity.get(entity.getType());
            // Spring Data maps every type it reads, including the types a query returns, which
            // are not stored anywhere. Such a type has no identifier and no repository, and no
            // entity refers to it. It is listed as is, without a table.
            boolean queryResult = id == null && repository == null && !parts.referenced().contains(entity.getType());
            List<InfoItem> details = new ArrayList<>();
            details.add(InfoItem.code("Class", entity.getType().getName()));
            List<String> properties = new ArrayList<>();
            entity.doWithAll(property -> properties.add(described(property)));
            if (!properties.isEmpty()) {
                details.add(InfoItem.code("Properties", properties));
            }
            rows.add(TableRow.builder()
                    .id(entity.getType().getName())
                    .cells(ClassUtils.getShortName(entity.getType()), queryResult ? "" : entity.getQualifiedTableName().getReference(),
                            (id != null) ? id.getName() : "", (repository != null) ? ClassUtils.getShortName(repository) : "")
                    .description(queryResult ? QUERY_RESULT : null)
                    .details(details)
                    .build());
        }
        return rows;
    }

    /**
     * The types that other entities refer to, which are part of their aggregate and stored in
     * tables of their own, and the types they embed, which are stored in their tables.
     */
    private Parts parts() {
        Parts parts = new Parts(new HashSet<>(), new HashSet<>());
        for (RelationalPersistentEntity<?> entity : this.mappingContext.getPersistentEntities()) {
            entity.doWithAll(property -> {
                if (property.isEmbedded()) {
                    parts.embedded().add(property.getActualType());
                } else if (property.isEntity()) {
                    parts.referenced().add(property.getActualType());
                }
            });
        }
        return parts;
    }

    /**
     * The entities the page lists. A type that is only ever embedded has no table of its own,
     * so it is not listed, as with the embeddable types of JPA. It shows in the properties of
     * the entities that embed it.
     */
    private List<RelationalPersistentEntity<?>> listed(Parts parts) {
        List<RelationalPersistentEntity<?>> listed = new ArrayList<>();
        for (RelationalPersistentEntity<?> entity : this.mappingContext.getPersistentEntities()) {
            Class<?> type = entity.getType();
            if (!parts.embedded().contains(type) || parts.referenced().contains(type) || entity.getIdProperty() != null) {
                listed.add(entity);
            }
        }
        return listed;
    }

    private record Parts(Set<Class<?>> referenced, Set<Class<?>> embedded) {}

    /**
     * A property of an entity: its name, its column or the entities it refers to, and its type.
     */
    private static String described(RelationalPersistentProperty property) {
        String type = ClassUtils.getShortName(property.getActualType());
        if (property.isEmbedded()) {
            return "%s: embedded %s".formatted(property.getName(), type);
        }
        if (property.isEntity()) {
            return "%s: %s %s".formatted(property.getName(), property.isCollectionLike() || property.isMap() ? "many" : "one", type);
        }
        return "%s: %s (%s)".formatted(property.getName(), property.getColumnName().getReference(), declaredType(property));
    }

    /**
     * The type of a property stored in a column, as declared: an array or a collection is shown
     * as such, with its element type, and not by the element type alone.
     */
    private static String declaredType(RelationalPersistentProperty property) {
        if (property.isArray()) {
            return ClassUtils.getShortName(property.getType());
        }
        if (property.isCollectionLike()) {
            return "%s<%s>".formatted(ClassUtils.getShortName(property.getType()), ClassUtils.getShortName(property.getActualType()));
        }
        return ClassUtils.getShortName(property.getType());
    }

}
