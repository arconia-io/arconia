package io.arconia.dev.ui.modules.data.neo4j.movies;

import java.util.List;

import org.springframework.data.neo4j.core.schema.Id;
import org.springframework.data.neo4j.core.schema.Node;
import org.springframework.data.neo4j.core.schema.Property;
import org.springframework.data.neo4j.core.schema.Relationship;
import org.springframework.data.neo4j.core.schema.Relationship.Direction;

/**
 * A test node for the Spring Data Neo4j module.
 */
@Node
public class Movie {

    @Id
    String title;

    @Property("year")
    Integer released;

    @Relationship(type = "ACTED_IN", direction = Direction.INCOMING)
    List<ActedIn> actors;

    @Relationship(type = "DIRECTED", direction = Direction.INCOMING)
    List<Person> directors;

}
