package io.arconia.dev.ui.modules.data.neo4j.movies;

import java.util.List;

import org.springframework.data.neo4j.core.schema.RelationshipId;
import org.springframework.data.neo4j.core.schema.RelationshipProperties;
import org.springframework.data.neo4j.core.schema.TargetNode;

/**
 * A test class holding the properties of a relationship for the Spring Data Neo4j module.
 */
@RelationshipProperties
public class ActedIn {

    @RelationshipId
    String id;

    List<String> roles;

    @TargetNode
    Person person;

}
