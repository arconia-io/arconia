package io.arconia.dev.ui.modules.data.redis;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.data.redis.autoconfigure.DataRedisRepositoriesAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.data.redis.sessions.Cart;
import io.arconia.dev.ui.modules.data.redis.sessions.CartRepository;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DataRedisDevUiModuleAutoConfiguration}, using the entity and the
 * repository of the {@code sessions} package. No Redis server is needed, because nothing
 * connects to one until the application uses it.
 */
class DataRedisDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataRedisAutoConfiguration.class, DataRedisRepositoriesAutoConfiguration.class,
                    DataRedisDevUiModuleAutoConfiguration.class))
            .withUserConfiguration(SessionsConfiguration.class)
            .withPropertyValues("spring.data.redis.host=redis.example.com", "spring.data.redis.port=6380", "spring.data.redis.database=2",
                    "spring.data.redis.username=shop", "spring.data.redis.password=s3cret");

    @Test
    void moduleIsContributedInDevModeToAnApplicationThatConnectsToRedis() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("spring-data-redis");
                    assertThat(module.getTitle()).isEqualTo("Spring Data Redis");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.data.redis");
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Spring Data Redis", "Lettuce");
                    assertThat(module.getDescription())
                            .isEqualTo("Spring Data Redis provides access to Redis from Spring applications, from low-level connections to templates and repositories.");
                    assertThat(module.getItems().get()).containsExactly(
                            InfoItem.of("Mode", "Standalone"),
                            InfoItem.builder().label("Server").value("redis.example.com:6380").code(true).build(),
                            InfoItem.builder().label("Database index").value("2").code(true).build(),
                            InfoItem.builder().label("User").value("shop").code(true).build(),
                            InfoItem.builder().label("Client").value("Lettuce").build());
                    assertThat(module.getItems().get().toString()).doesNotContain("s3cret");
                });
    }

    @Test
    void entitiesAndRepositoriesAreListedWhenTheApplicationHasRedisRepositories() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("entities", "repositories");

                    List<TableRow> entities = rows(module, 0);
                    assertThat(entities).singleElement().satisfies(row -> {
                        assertThat(row.getId()).isEqualTo(Cart.class.getName());
                        assertThat(texts(row)).containsExactly("Cart", "carts", "id", "CartRepository");
                        assertThat(detail(row, "Time to live")).containsExactly("3600 seconds");
                        assertThat(detail(row, "Properties")).containsExactlyInAnyOrder("id (String)", "customer (String), indexed",
                                "items (Integer)");
                    });

                    List<TableRow> repositories = rows(module, 1);
                    assertThat(repositories).singleElement().satisfies(row -> {
                        assertThat(row.getId()).isEqualTo(CartRepository.class.getName());
                        assertThat(texts(row)).containsExactly("CartRepository", "Cart", "String");
                        assertThat(detail(row, "Query methods")).containsExactly("findByCustomer(String)");
                    });
                });
    }

    /**
     * An application that turns the Redis repositories off, to use Redis through a template,
     * as a cache or for its sessions, gets a card with the server details and no pages.
     */
    @Test
    void moduleHasTheServerAloneWhenRedisRepositoriesAreTurnedOff() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.data.redis.repositories.enabled=false")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getPages()).isEmpty();
                    assertThat(module.getItems().get()).extracting(item -> item.getLabel())
                            .containsExactly("Mode", "Server", "Database index", "User", "Client");
                });
    }

    /**
     * Spring Boot sets up Redis repositories whether the application has any or not, so the
     * pages exist before the first repository does, as for the other stores.
     */
    @Test
    void moduleHasItsPagesBeforeTheApplicationHasARepositoryForRedis() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataRedisAutoConfiguration.class, DataRedisRepositoriesAutoConfiguration.class,
                        DataRedisDevUiModuleAutoConfiguration.class))
                .withUserConfiguration(NoRepositoriesConfiguration.class)
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("entities", "repositories");
                    assertThat(module.getPages()).extracting(page -> page.count().get()).containsExactly(0, 0);
                    assertThat(rows(module, 0)).isEmpty();
                    assertThat(rows(module, 1)).isEmpty();
                    assertThat(module.getItems().get()).extracting(item -> item.getLabel()).containsExactly("Mode", "Server", "Database index", "Client");
                });
    }

    @Test
    void clusterIsToldByItsNodes() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.data.redis.cluster.nodes=redis-1.example.com:7000,redis-2.example.com:7001",
                        "spring.data.redis.repositories.enabled=false")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).startsWith(
                        InfoItem.of("Mode", "Cluster"),
                        InfoItem.builder().label("Cluster nodes").values(List.of("redis-1.example.com:7000", "redis-2.example.com:7001"))
                                .code(true).build()));
    }

    @Test
    void sentinelsAreToldWithTheMasterTheyWatch() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.data.redis.sentinel.master=shop-master",
                        "spring.data.redis.sentinel.nodes=sentinel-1.example.com:26379,sentinel-2.example.com:26379",
                        "spring.data.redis.repositories.enabled=false")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).startsWith(
                        InfoItem.of("Mode", "Sentinel"),
                        InfoItem.builder().label("Master").value("shop-master").code(true).build(),
                        InfoItem.builder().label("Sentinels").values(List.of("sentinel-1.example.com:26379", "sentinel-2.example.com:26379"))
                                .code(true).build(),
                        InfoItem.builder().label("Database index").value("2").code(true).build()));
    }

    /**
     * The version of the client is read from a class of its library. When that class is
     * missing, the client is still shown, without a version.
     */
    @Test
    void clientIsToldWithoutAVersionWhenItsLibraryCannotBeRead() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataRedisDevUiModuleAutoConfiguration.class))
                .withUserConfiguration(OwnConnectionConfiguration.class)
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader("io.lettuce"))
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Spring Data Redis");
                    assertThat(module.getItems().get()).containsExactly(InfoItem.of("Client", "Lettuce"));
                });
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    /**
     * The card shows the connection as Spring Boot configures it, so an application that
     * connects to Redis without the Redis support of Spring Boot doesn't get the module.
     */
    @Test
    void moduleIsNotContributedWithoutTheRedisSupportOfSpringBoot() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataRedisDevUiModuleAutoConfiguration.class))
                .withUserConfiguration(OwnConnectionConfiguration.class)
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader("org.springframework.boot.data.redis"))
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedToAnApplicationThatDoesNotConnectToRedis() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataRedisDevUiModuleAutoConfiguration.class))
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
    static class OwnConnectionConfiguration {

        @Bean
        LettuceConnectionFactory redisConnectionFactory() {
            return new LettuceConnectionFactory("redis.example.com", 6380);
        }

    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackageClasses = Cart.class)
    static class SessionsConfiguration {}

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage(basePackages = "io.arconia.dev.ui.modules.data.redis.nothing")
    static class NoRepositoriesConfiguration {}

}
