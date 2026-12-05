package io.arconia.dev.ui.modules.data.neo4j;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.springframework.data.neo4j.core.mapping.GraphPropertyDescription;
import org.springframework.data.neo4j.core.mapping.Neo4jMappingContext;
import org.springframework.data.neo4j.core.mapping.Neo4jPersistentEntity;
import org.springframework.data.neo4j.core.mapping.Neo4jPersistentProperty;
import org.springframework.data.neo4j.core.mapping.NodeDescription;
import org.springframework.data.neo4j.core.mapping.RelationshipDescription;
import org.springframework.data.neo4j.core.schema.Relationship.Direction;
import org.springframework.util.ClassUtils;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.data.commons.RepositoriesPage;

/**
 * The page of the Spring Data Neo4j module that lists the classes Spring Data Neo4j maps to the
 * nodes of the graph, each with its labels, its identifier, and the repository that manages it.
 * The relationships of a node are among its details. A class that holds the properties of a
 * relationship is not a node, so it shows only in the relationship it belongs to.
 */
final class DataNeo4jEntitiesPage {

    private final Neo4jMappingContext mappingContext;

    private final RepositoriesPage repositories;

    DataNeo4jEntitiesPage(Neo4jMappingContext mappingContext, RepositoriesPage repositories) {
        this.mappingContext = mappingContext;
        this.repositories = repositories;
    }

    TablePage page() {
        return TablePage.builder()
                .id("entities")
                .title("Entities")
                .icon("table-2")
                .columns("Entity", "Labels", "Identifier", "Repository")
                .rows(this::rows)
                .build();
    }

    int count() {
        return nodes().size();
    }

    private List<TableRow> rows() {
        Map<Class<?>, Class<?>> repositoriesByEntity = repositories.byEntity();
        List<Neo4jPersistentEntity<?>> nodes = nodes();
        nodes.sort(Comparator.comparing(node -> ClassUtils.getShortName(node.getType()), String.CASE_INSENSITIVE_ORDER));
        List<TableRow> rows = new ArrayList<>();
        for (Neo4jPersistentEntity<?> node : nodes) {
            Neo4jPersistentProperty id = node.getIdProperty();
            Class<?> repository = repositoriesByEntity.get(node.getType());
            List<InfoItem> details = new ArrayList<>();
            details.add(InfoItem.code("Class", node.getType().getName()));
            List<String> properties = node.getGraphProperties().stream()
                    .filter(property -> !property.isRelationship() && !property.isInternalIdProperty())
                    .map(DataNeo4jEntitiesPage::described)
                    .toList();
            if (!properties.isEmpty()) {
                details.add(InfoItem.code("Properties", properties));
            }
            List<String> relationships = node.getRelationships().stream().map(DataNeo4jEntitiesPage::described).toList();
            if (!relationships.isEmpty()) {
                details.add(InfoItem.code("Relationships", relationships));
            }
            rows.add(TableRow.builder()
                    .id(node.getType().getName())
                    .cells(ClassUtils.getShortName(node.getType()), String.join(", ", node.getStaticLabels()),
                            (id != null) ? id.getName() : "", (repository != null) ? ClassUtils.getShortName(repository) : "")
                    .details(details)
                    .build());
        }
        return rows;
    }

    /**
     * The classes mapped to nodes, leaving out those that hold the properties of a relationship.
     */
    private List<Neo4jPersistentEntity<?>> nodes() {
        List<Neo4jPersistentEntity<?>> nodes = new ArrayList<>();
        for (Neo4jPersistentEntity<?> entity : mappingContext.getPersistentEntities()) {
            if (!entity.isRelationshipPropertiesEntity()) {
                nodes.add(entity);
            }
        }
        return nodes;
    }

    /**
     * A property of a node: its name, the name of the graph property it is stored in when that
     * is a different one, and its type.
     */
    private static String described(GraphPropertyDescription property) {
        String type = ClassUtils.getShortName(property.getActualType());
        if (property.getFieldName().equals(property.getPropertyName())) {
            return "%s (%s)".formatted(property.getFieldName(), type);
        }
        return "%s: %s (%s)".formatted(property.getFieldName(), property.getPropertyName(), type);
    }

    /**
     * A relationship of a node: the field that holds it, its type, the direction it goes in, the
     * node at its other end, and the class that holds its properties, if any. A dynamic
     * relationship takes its type from the keys of a map, so it has none of its own.
     */
    private static String described(RelationshipDescription relationship) {
        String type = relationship.isDynamic() ? "(any type)" : relationship.getType();
        String arrow = (relationship.getDirection() == Direction.OUTGOING) ? "→" : "←";
        String described = "%s: %s %s %s".formatted(relationship.getFieldName(), type, arrow, shortName(relationship.getTarget()));
        NodeDescription<?> properties = relationship.getRelationshipPropertiesEntity();
        return (relationship.hasRelationshipProperties() && properties != null) ? described + ", with " + shortName(properties) : described;
    }

    private static String shortName(NodeDescription<?> node) {
        return ClassUtils.getShortName(node.getUnderlyingClass());
    }

}
