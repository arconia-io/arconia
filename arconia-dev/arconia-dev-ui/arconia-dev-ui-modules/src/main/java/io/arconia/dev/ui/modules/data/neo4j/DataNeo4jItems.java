package io.arconia.dev.ui.modules.data.neo4j;

import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.neo4j.core.DatabaseSelectionProvider;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;

/**
 * What the card of the Spring Data Neo4j module shows: the database Spring Data Neo4j works
 * with. The server it connects to is on the card of the Neo4j module.
 */
final class DataNeo4jItems {

    private final ObjectProvider<DatabaseSelectionProvider> databaseSelectionProviders;

    DataNeo4jItems(ObjectProvider<DatabaseSelectionProvider> databaseSelectionProviders) {
        this.databaseSelectionProviders = databaseSelectionProviders;
    }

    List<CardItem> items() {
        DatabaseSelectionProvider provider = databaseSelectionProviders.getIfUnique();
        if (provider == null) {
            return List.of();
        }
        // Without a database of its own, Spring Data Neo4j works with the one the server
        // chooses, which this card doesn't ask the server about.
        String database = provider.getDatabaseSelection().getValue();
        return List.of((database != null) ? InfoItem.code("Database", database) : InfoItem.of("Database", "Server default"));
    }

}
