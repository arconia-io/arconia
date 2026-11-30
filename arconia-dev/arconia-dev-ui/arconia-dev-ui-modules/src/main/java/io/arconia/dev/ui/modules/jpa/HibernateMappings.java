package io.arconia.dev.ui.modules.jpa;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.metamodel.MappingMetamodel;
import org.hibernate.metamodel.mapping.AttributeMapping;
import org.hibernate.persister.entity.EntityPersister;
import org.jspecify.annotations.Nullable;

/**
 * Where Hibernate stores the entities of an entity manager factory: the table and column names,
 * as it resolved them from the mappings and the naming strategy of the application. Only used
 * when Hibernate is on the class path.
 */
final class HibernateMappings {

    static final String SESSION_FACTORY_TYPE = "org.hibernate.engine.spi.SessionFactoryImplementor";

    private final MappingMetamodel metamodel;

    private HibernateMappings(MappingMetamodel metamodel) {
        this.metamodel = metamodel;
    }

    /**
     * The mappings of an entity manager factory, if Hibernate is its provider.
     */
    static @Nullable HibernateMappings of(EntityManagerFactory entityManagerFactory) {
        try {
            return new HibernateMappings(entityManagerFactory.unwrap(SessionFactoryImplementor.class).getMappingMetamodel());
        } catch (RuntimeException ex) {
            // Another provider refuses, with whichever exception it chooses.
            return null;
        }
    }

    /**
     * The table of the entity of the given class, if Hibernate knows the entity.
     */
    @Nullable String table(Class<?> entityType) {
        EntityPersister entity = this.metamodel.findEntityDescriptor(entityType);
        return (entity != null) ? entity.getMappedTableDetails().getTableName() : null;
    }

    /**
     * The columns an attribute of an entity is stored in. There are none for an attribute that
     * is not stored in the table of the entity, or that Hibernate has no column information
     * for.
     */
    List<String> columns(Class<?> entityType, String attributeName) {
        List<String> columns = new ArrayList<>();
        try {
            EntityPersister entity = this.metamodel.findEntityDescriptor(entityType);
            AttributeMapping attribute = (entity != null) ? entity.findAttributeMapping(attributeName) : null;
            if (attribute != null) {
                attribute.forEachSelectable((index, selectable) -> columns.add(selectable.getSelectionExpression()));
            } else if (entity != null && entity.getIdentifierMapping().getAttributeName() != null
                    && entity.getIdentifierMapping().getAttributeName().equals(attributeName)) {
                entity.getIdentifierMapping().forEachSelectable((index, selectable) -> columns.add(selectable.getSelectionExpression()));
            }
        } catch (RuntimeException ex) {
            // Hibernate has no columns for this attribute.
            columns.clear();
        }
        return columns;
    }

}
