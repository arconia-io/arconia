package io.arconia.dev.ui.modules.data.neo4j.movies;

import java.util.List;

import org.springframework.data.neo4j.repository.Neo4jRepository;

/**
 * A test repository for the Spring Data Neo4j module.
 */
public interface MovieRepository extends Neo4jRepository<Movie, String> {

    List<Movie> findByReleasedGreaterThan(Integer year);

}
