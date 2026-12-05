package io.arconia.dev.ui.modules.data.neo4j;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.neo4j.autoconfigure.DataNeo4jAutoConfiguration;
import org.springframework.boot.data.neo4j.autoconfigure.DataNeo4jRepositoriesAutoConfiguration;
import org.springframework.boot.neo4j.autoconfigure.Neo4jAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.data.neo4j.movies.Movie;
import io.arconia.dev.ui.modules.data.neo4j.movies.MovieRepository;
import io.arconia.dev.ui.modules.data.neo4j.movies.Person;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DataNeo4jDevUiModuleAutoConfiguration}.
 */
class DataNeo4jDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(Neo4jAutoConfiguration.class, DataNeo4jAutoConfiguration.class,
                    DataNeo4jRepositoriesAutoConfiguration.class, DataNeo4jDevUiModuleAutoConfiguration.class))
            .withUserConfiguration(MoviesConfiguration.class);

    @Test
    void moduleIsContributedInDevModeToAnApplicationWithSpringDataNeo4j() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("spring-data-neo4j");
                    assertThat(module.getTitle()).isEqualTo("Spring Data Neo4j");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.data.neo4j");
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Spring Data Neo4j");
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("entities", "repositories");
                    // The class holding the properties of a relationship is not a node, so it isn't counted.
                    assertThat(module.getPages()).extracting(page -> page.count().get()).containsExactly(2, 1);
                    // Without a database of its own, Spring Data Neo4j works with the one of the server.
                    assertThat(module.getItems().get()).containsExactly(InfoItem.of("Database", "Server default"));
                });
    }

    @Test
    void databaseIsShownWhenTheApplicationSetsOne() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.data.neo4j.database=movies")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get())
                        .containsExactly(InfoItem.code("Database", "movies")));
    }

    @Test
    void nodesAreListedWithTheirLabelsPropertiesAndRelationships() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    List<TableRow> rows = rows(context.getBean(DevUiModule.class), 0);
                    assertThat(rows).extracting(TableRow::getId).containsExactly(Movie.class.getName(), Person.class.getName());

                    TableRow movie = rows.get(0);
                    assertThat(texts(movie)).containsExactly("Movie", "Movie", "title", "MovieRepository");
                    // A property shows the name it has in the graph when that's a different one.
                    assertThat(detail(movie, "Properties")).containsExactlyInAnyOrder("title (String)", "released: year (Integer)");
                    assertThat(detail(movie, "Relationships")).containsExactlyInAnyOrder("actors: ACTED_IN ← Person, with ActedIn",
                            "directors: DIRECTED ← Person");

                    TableRow person = rows.get(1);
                    assertThat(texts(person)).containsExactly("Person", "Person, Artist", "id", "");
                    // An identifier that Neo4j generates is not one of the properties of the node.
                    assertThat(detail(person, "Properties")).containsExactly("name (String)");
                    assertThat(person.getDetails()).extracting(InfoItem::getLabel).doesNotContain("Relationships");
                });
    }

    @Test
    void repositoriesAreListed() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(rows(context.getBean(DevUiModule.class), 1)).singleElement().satisfies(row -> {
                    assertThat(row.getId()).isEqualTo(MovieRepository.class.getName());
                    assertThat(texts(row)).containsExactly("MovieRepository", "Movie", "String");
                    assertThat(detail(row, "Query methods")).containsExactly("findByReleasedGreaterThan(Integer)");
                }));
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    /**
     * An application that uses the driver alone, as the Neo4j vector store of Spring AI does,
     * gets the card of the Neo4j module only.
     */
    @Test
    void moduleIsNotContributedToAnApplicationWithoutSpringDataNeo4j() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader("org.springframework.data.neo4j"))
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    private static List<TableRow> rows(DevUiModule module, int page) {
        return ((TablePage) module.getPages().get(page).page()).getRows().get();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(cell -> cell.text()).toList();
    }

    private static List<String> detail(TableRow row, String label) {
        return row.getDetails().stream().filter(item -> item.getLabel().equals(label)).map(InfoItem::getValues).findFirst().orElseThrow();
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = Movie.class)
    static class MoviesConfiguration {}

}
