package io.arconia.dev.ui.modules.data.jpa;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactoryBean;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.data.jpa.catalog.Product;
import io.arconia.dev.ui.modules.data.jpa.catalog.ProductRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link DataJpaDevUiModuleAutoConfiguration}, using the entities and the
 * repository of the {@code catalog} package, on an in-memory database with Hibernate.
 */
class DataJpaDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, TransactionAutoConfiguration.class,
                    HibernateJpaAutoConfiguration.class, DataJpaRepositoriesAutoConfiguration.class,
                    DataJpaDevUiModuleAutoConfiguration.class))
            .withUserConfiguration(CatalogConfiguration.class)
            .withPropertyValues("spring.datasource.generate-unique-name=true");

    @Test
    void moduleIsContributedInDevModeToAnApplicationWithSpringDataJpa() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("spring-data-jpa");
                    assertThat(module.getTitle()).isEqualTo("Spring Data JPA");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.data.jpa");
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Spring Data JPA");
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("entities", "repositories");
                    assertThat(module.getPages().get(0).count().get()).isEqualTo(2);
                    assertThat(module.getPages().get(1).count().get()).isEqualTo(1);
                    assertThat(module.getItems().get()).isEmpty();
                });
    }

    /**
     * The entities are the same as in the JPA module, here each with its repository.
     */
    @Test
    void entitiesAreListedWithTheRepositoryThatManagesThem() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    List<TableRow> rows = rows(module, 0);

                    assertThat(((TablePage) module.getPages().get(0).page()).getColumns())
                            .containsExactly("Entity", "Table", "Identifier", "Repository");
                    assertThat(rows).extracting(row -> texts(row)).containsExactly(
                            List.of("Category", "product_category", "id", ""), List.of("Product", "products", "id", "ProductRepository"));
                });
    }

    @Test
    void repositoriesAreListedWithWhatTheyManage() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    List<TableRow> rows = rows(context.getBean(DevUiModule.class), 1);

                    assertThat(rows).singleElement().satisfies(row -> {
                        assertThat(row.getId()).isEqualTo(ProductRepository.class.getName());
                        assertThat(texts(row)).containsExactly("ProductRepository", "Product", "Long");
                        assertThat(detail(row, "Extends")).containsExactly("JpaRepository");
                        assertThat(detail(row, "Query methods")).containsExactly("findByDisplayName(String)", "findCheaperThan(BigDecimal)");
                        // A query written over several lines is shown on one line.
                        assertThat(detail(row, "Queries")).containsExactly("findCheaperThan: select p from Product p where p.price < :price");
                    });
                });
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedWithoutTheRepositoriesOfSpringDataJpa() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataJpaDevUiModuleAutoConfiguration.class))
                .withBean(JpaMetamodelMappingContext.class, () -> mock(JpaMetamodelMappingContext.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader(JpaRepositoryFactoryBean.class))
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    /**
     * An application that uses JPA without repositories only gets the JPA module.
     */
    @Test
    void moduleIsNotContributedToAnApplicationWithoutSpringDataJpaRepositories() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, TransactionAutoConfiguration.class,
                        HibernateJpaAutoConfiguration.class, DataJpaDevUiModuleAutoConfiguration.class))
                .withUserConfiguration(CatalogConfiguration.class)
                .withPropertyValues("spring.datasource.generate-unique-name=true")
                .withSystemProperties("arconia.bootstrap.mode=dev")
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
    @AutoConfigurationPackage(basePackageClasses = Product.class)
    static class CatalogConfiguration {}

}
