package io.arconia.dev.ui.modules.data.neo4j.movies;

import org.springframework.data.neo4j.core.schema.GeneratedValue;
import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;

/**
 * A test node for the Spring Data Neo4j module, with a label next to its primary one and an
 * identifier that Neo4j generates.
 */
@Node(primaryLabel = "Person", labels = "Artist")
public class Person {

    @Id
    @GeneratedValue
    String id;

    String name;

}
