package io.arconia.dev.ui.modules.data.jdbc;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.jdbc.autoconfigure.DataJdbcRepositoriesAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jdbc.core.mapping.JdbcMappingContext;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.data.jdbc.shop.Customer;
import io.arconia.dev.ui.modules.data.jdbc.shop.CustomerRepository;
import io.arconia.dev.ui.modules.data.jdbc.shop.Purchase;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DataJdbcDevUiModuleAutoConfiguration}, using the entities and
 * the repository of the {@code shop} package, on an in-memory database.
 */
class DataJdbcDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
                    DataSourceTransactionManagerAutoConfiguration.class, DataJdbcRepositoriesAutoConfiguration.class,
                    DataJdbcDevUiModuleAutoConfiguration.class))
            .withUserConfiguration(ShopConfiguration.class)
            .withPropertyValues("spring.datasource.generate-unique-name=true");

    @Test
    void moduleIsContributedInDevModeToAnApplicationWithSpringDataJdbc() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("spring-data-jdbc");
                    assertThat(module.getTitle()).isEqualTo("Spring Data JDBC");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.data.jdbc");
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Spring Data JDBC");
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("entities", "repositories");
                    assertThat(module.getPages().get(0).count().get()).isEqualTo(2);
                    assertThat(module.getPages().get(1).count().get()).isEqualTo(1);
                    assertThat(module.getItems().get()).containsExactly(InfoItem.code("Dialect", "JdbcH2Dialect"));
                });
    }

    /**
     * The rows and the count leave out a type that is only embedded, which is stored in the
     * table of the entity that embeds it.
     */
    @Test
    void entitiesAreListedWithWhereTheyAreStored() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    List<TableRow> rows = rows(context.getBean(DevUiModule.class), 0);

                    assertThat(rows).extracting(TableRow::getId).containsExactly(Customer.class.getName(), Purchase.class.getName());
                    assertThat(texts(rows.get(0))).containsExactly("Customer", "customers", "id", "CustomerRepository");
                    assertThat(texts(rows.get(1))).containsExactly("Purchase", "purchase", "id", "");
                    assertThat(detail(rows.get(0), "Class")).containsExactly(Customer.class.getName());
                    assertThat(detail(rows.get(0), "Properties")).containsExactlyInAnyOrder("id: id (Long)", "fullName: full_name (String)",
                            "email: email_address (String)", "photo: photo (byte[])", "tags: tags (List<String>)", "address: embedded Customer.Address",
                            "purchases: many Purchase");
                    assertThat(detail(rows.get(1), "Properties")).containsExactlyInAnyOrder("id: id (Long)", "product: product (String)");
                });
    }

    @Test
    void repositoriesAreListedWithWhatTheyManage() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    List<TableRow> rows = rows(context.getBean(DevUiModule.class), 1);

                    assertThat(rows).singleElement().satisfies(row -> {
                        assertThat(row.getId()).isEqualTo(CustomerRepository.class.getName());
                        assertThat(texts(row)).containsExactly("CustomerRepository", "Customer", "Long");
                        assertThat(detail(row, "Interface")).containsExactly(CustomerRepository.class.getName());
                        assertThat(detail(row, "Entity")).containsExactly(Customer.class.getName());
                        assertThat(detail(row, "Extends")).containsExactly("ListCrudRepository");
                        assertThat(detail(row, "Query methods")).containsExactly("findByEmail(String)", "findByFullName(String)");
                        // Only the method that declares its query shows it. The other query is derived from the method name.
                        assertThat(detail(row, "Queries")).containsExactly("findByEmail: select * from customers where email_address = :email");
                    });
                });
    }

    /**
     * Spring Data also maps the types that a query returns. Such a type is listed as what it
     * is, without the table that its class name would map to.
     */
    @Test
    void typeThatAQueryReturnsIsNotListedWithATable() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    context.getBean(JdbcMappingContext.class).getRequiredPersistentEntity(PurchaseCount.class);

                    List<TableRow> rows = rows(context.getBean(DevUiModule.class), 0);

                    assertThat(rows).extracting(row -> texts(row).get(0)).containsExactly("Customer",
                            "DataJdbcDevUiModuleAutoConfigurationTests.PurchaseCount", "Purchase");
                    assertThat(texts(rows.get(1)).subList(1, 4)).containsExactly("", "", "");
                    assertThat(rows.get(1).getDescription()).isEqualTo(DataJdbcEntitiesPage.QUERY_RESULT);
                    // A part of an aggregate has no repository either, but it keeps its table.
                    assertThat(texts(rows.get(2))).containsExactly("Purchase", "purchase", "id", "");
                    assertThat(rows.get(2).getDescription()).isNull();
                });
    }

    record PurchaseCount(String product, long count) {
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedToAnApplicationThatDoesNotUseSpringDataJdbc() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataJdbcDevUiModuleAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    /**
     * An application with several databases can have a mapping context for each. The module
     * has no way to tell which one to show, and must not stop the application from starting.
     */
    @Test
    void moduleIsNotContributedToAnApplicationWithSeveralMappingContexts() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataJdbcDevUiModuleAutoConfiguration.class))
                .withUserConfiguration(TwoMappingContextsConfiguration.class)
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(DevUiModule.class);
                });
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
    @AutoConfigurationPackage(basePackageClasses = Customer.class)
    static class ShopConfiguration {}

    @Configuration(proxyBeanMethods = false)
    static class TwoMappingContextsConfiguration {

        @Bean
        JdbcMappingContext ordersMappingContext() {
            return new JdbcMappingContext();
        }

        @Bean
        JdbcMappingContext billingMappingContext() {
            return new JdbcMappingContext();
        }

    }

}
