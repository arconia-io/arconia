package io.arconia.dev.ui.modules.jpa;

import java.util.List;

import javax.sql.DataSource;

import jakarta.persistence.EntityManagerFactory;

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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.support.OpenEntityManagerInViewInterceptor;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.data.jpa.catalog.Category;
import io.arconia.dev.ui.modules.data.jpa.catalog.Product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link JpaDevUiModuleAutoConfiguration}, using the entities and the
 * repository of the {@code catalog} package, on an in-memory database with Hibernate.
 */
class JpaDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, TransactionAutoConfiguration.class,
                    HibernateJpaAutoConfiguration.class, DataJpaRepositoriesAutoConfiguration.class,
                    JpaDevUiModuleAutoConfiguration.class))
            .withUserConfiguration(CatalogConfiguration.class)
            .withPropertyValues("spring.datasource.generate-unique-name=true");

    @Test
    void moduleIsContributedInDevModeToAnApplicationWithJpa() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("jpa");
                    assertThat(module.getTitle()).isEqualTo("JPA");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.jpa");
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Hibernate");
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("entities", "schema");
                    assertThat(module.getPages().get(0).count().get()).isEqualTo(2);
                    assertThat(module.getPages().get(1).count()).isNull();
                    assertThat(module.getItems().get()).extracting(CardItem::getLabel).containsExactly("Provider", "Schema");
                    assertThat(module.getItems().get().getFirst()).isEqualTo(InfoItem.of("Provider", "Hibernate"));
                    assertThat(module.getItems().get().getLast()).isEqualTo(
                            InfoItem.builder().label("Schema").value("create-drop").code(true).build());
                });
    }

    /**
     * Spring Boot leaves the setting out when the provider must not touch the schema, for
     * example when migrations manage it. The card then shows {@code none} instead of nothing.
     */
    @Test
    void cardTellsWhenTheSchemaIsLeftAlone() {
        contextRunner
                .withPropertyValues("spring.jpa.hibernate.ddl-auto=none")
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get())
                        .contains(InfoItem.builder().label("Schema").value("none").code(true).build()));
    }

    /**
     * The setting has a name in the JPA specification and one in Hibernate. When an application
     * sets both, Hibernate follows the one of the specification, and so does the card.
     */
    @Test
    void cardTellsTheSchemaSettingThatHibernateFollowsWhenBothAreSet() {
        contextRunner
                .withPropertyValues("spring.jpa.hibernate.ddl-auto=validate",
                        "spring.jpa.properties.jakarta.persistence.schema-generation.database.action=drop-and-create")
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get())
                        .contains(InfoItem.builder().label("Schema").value("drop-and-create").code(true).build()));
    }

    /**
     * Spring Boot keeps the entity manager open while a web request is handled unless the
     * application turns that off, and the card shows when it is enabled.
     */
    @Test
    void cardTellsWhenTheEntityManagerIsKeptOpenInTheView() {
        contextRunner
                .withBean(OpenEntityManagerInViewInterceptor.class)
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).last()
                        .isEqualTo(InfoItem.of("Open in view", "Enabled")));
    }

    @Test
    void entitiesAreListedWithWhereHibernateStoresThem() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    List<TableRow> rows = rows(context.getBean(DevUiModule.class), 0);

                    assertThat(rows).extracting(TableRow::getId).containsExactly(Category.class.getName(), Product.class.getName());
                    // JPA knows nothing about repositories, so the page doesn't show them, even
                    // when the application has some.
                    assertThat(texts(rows.get(0))).containsExactly("Category", "product_category", "id");
                    assertThat(texts(rows.get(1))).containsExactly("Product", "products", "id");
                    assertThat(detail(rows.get(0), "Entity name")).containsExactly("ProductCategory");
                    assertThat(detail(rows.get(0), "Properties")).containsExactly("id: id (Long)", "name: name (String)", "products: many Product");
                    assertThat(rows.get(1).getDetails()).extracting(InfoItem::getLabel).containsExactly("Class", "Properties");
                    assertThat(detail(rows.get(1), "Properties")).containsExactly("id: id (Long)", "category: one Category (category_id)",
                            "dimensions: embedded Dimensions", "displayName: display_name (String)", "photo: photo (byte[])",
                            "price: unit_price (BigDecimal)", "tags (List<String>)");
                });
    }

    /**
     * The scripts are generated for the database of the application, using its naming strategy.
     */
    @Test
    void schemaIsWrittenAsTheStatementsThatCreateAndDropIt() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    List<TableRow> rows = rows(context.getBean(DevUiModule.class), 1);

                    assertThat(rows).extracting(row -> texts(row).get(1)).contains("Create", "Drop").containsOnly("Create", "Drop");
                    assertThat(rows).filteredOn(row -> texts(row).get(1).equals("Create")).extracting(row -> texts(row).get(0))
                            .anySatisfy(sql -> assertThat(sql).startsWith("create table products ").contains("display_name", "unit_price"))
                            .anySatisfy(sql -> assertThat(sql).startsWith("create table product_category "));
                    assertThat(rows).filteredOn(row -> texts(row).get(1).equals("Drop")).extracting(row -> texts(row).get(0))
                            .anySatisfy(sql -> assertThat(sql).startsWith("drop table").contains("products"));
                });
    }

    /**
     * An application can have Hibernate format its SQL over several lines, which is common
     * during development. Each statement is still one complete row.
     */
    @Test
    void schemaStatementsStayWholeWhenTheApplicationFormatsItsSql() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.jpa.properties.hibernate.format_sql=true")
                .run(context -> {
                    List<TableRow> rows = rows(context.getBean(DevUiModule.class), 1);

                    assertThat(rows).filteredOn(row -> texts(row).get(1).equals("Create")).extracting(row -> texts(row).get(0))
                            .anySatisfy(sql -> assertThat(sql).startsWith("create table products ").contains("display_name", "unit_price"))
                            .allSatisfy(sql -> assertThat(sql).endsWith(";"));
                });
    }

    /**
     * Hibernate adds the script that loads the data of the application to the statements that
     * create the schema. The page is about the schema, so that script is left out.
     */
    @Test
    void schemaStatementsLeaveOutTheScriptThatLoadsData() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.jpa.properties.jakarta.persistence.sql-load-script-source=db/jpa-tests/load.sql")
                .run(context -> {
                    JdbcTemplate jdbc = new JdbcTemplate(context.getBean(DataSource.class));
                    assertThat(jdbc.queryForObject("select count(*) from product_category", Integer.class)).isEqualTo(1);

                    List<TableRow> rows = rows(context.getBean(DevUiModule.class), 1);

                    assertThat(rows).extracting(row -> texts(row).get(0))
                            .isNotEmpty()
                            .noneSatisfy(sql -> assertThat(sql).startsWithIgnoringCase("insert"));
                });
    }

    /**
     * Generating the scripts doesn't touch the database, even when the application has
     * Hibernate create and drop its schema: the tables still exist, with their data.
     */
    @Test
    void writingTheSchemaDoesNotChangeTheDatabase() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    JdbcTemplate jdbc = new JdbcTemplate(context.getBean(DataSource.class));
                    jdbc.update("insert into product_category (id, name) values (1, 'Chairs')");

                    List<TableRow> rows = rows(context.getBean(DevUiModule.class), 1);

                    assertThat(rows).isNotEmpty();
                    assertThat(jdbc.queryForObject("select count(*) from product_category", Integer.class)).isEqualTo(1);
                    assertThat(jdbc.queryForObject("select count(*) from products", Integer.class)).isZero();
                });
    }

    /**
     * A database that matches the entities has nothing to update. When it doesn't match, the
     * statements that would update it come first, and generating them changes nothing: the
     * missing column is still missing.
     */
    @Test
    void schemaTellsWhatWouldBringTheDatabaseInLineWithTheEntities() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    JdbcTemplate jdbc = new JdbcTemplate(context.getBean(DataSource.class));
                    assertThat(rows(module, 1)).extracting(row -> texts(row).get(1)).doesNotContain("Update");

                    jdbc.execute("alter table products drop column display_name");
                    List<TableRow> rows = rows(module, 1);

                    assertThat(texts(rows.getFirst()).get(1)).isEqualTo("Update");
                    assertThat(rows).filteredOn(row -> texts(row).get(1).equals("Update")).extracting(row -> texts(row).get(0))
                            .singleElement().asString().startsWith("alter table").contains("products", "display_name");
                    assertThat(jdbc.queryForList("select * from products")).isEmpty();
                    assertThat(jdbc.queryForObject(
                            "select count(*) from information_schema.columns where lower(table_name) = 'products' and lower(column_name) = 'display_name'",
                            Integer.class)).isZero();
                });
    }

    /**
     * JPA can run on a provider other than Hibernate. The card then shows only what JPA itself
     * knows, without a provider name and without a version.
     */
    @Test
    void providerIsNotToldWithoutHibernate() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JpaDevUiModuleAutoConfiguration.class))
                .withBean(EntityManagerFactory.class, () -> mock(EntityManagerFactory.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader("org.hibernate"))
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getLibraries()).isEmpty();
                    assertThat(module.getItems().get()).containsExactly(InfoItem.code("Schema", "none"));
                });
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedWithoutTheJpaSupportOfSpringFramework() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JpaDevUiModuleAutoConfiguration.class))
                .withBean(EntityManagerFactory.class, () -> mock(EntityManagerFactory.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader(LocalContainerEntityManagerFactoryBean.class))
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedToAnApplicationThatDoesNotUseJpa() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JpaDevUiModuleAutoConfiguration.class))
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
