package io.arconia.dev.ui.modules.session;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.session.autoconfigure.SessionAutoConfiguration;
import org.springframework.boot.session.data.redis.autoconfigure.SessionDataRedisAutoConfiguration;
import org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.session.config.annotation.web.http.EnableSpringHttpSession;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link SessionDevUiModuleAutoConfiguration}.
 */
class SessionDevUiModuleAutoConfigurationTests {

    private static final WebApplicationContextRunner jdbcRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
                    DataSourceTransactionManagerAutoConfiguration.class, JdbcSessionAutoConfiguration.class, SessionAutoConfiguration.class,
                    SessionDevUiModuleAutoConfiguration.class))
            .withPropertyValues("spring.datasource.generate-unique-name=true");

    private static final WebApplicationContextRunner redisRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataRedisAutoConfiguration.class, SessionDataRedisAutoConfiguration.class,
                    SessionAutoConfiguration.class, SessionDevUiModuleAutoConfiguration.class));

    @Test
    void moduleIsContributedInDevModeToAnApplicationThatKeepsItsSessionsInADatabase() {
        jdbcRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.session.timeout=45m", "spring.session.jdbc.table-name=SHOP_SESSIONS",
                        "spring.session.jdbc.initialize-schema=never")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("spring-session");
                    assertThat(module.getTitle()).isEqualTo("Spring Session");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.session");
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Spring Session");
                    assertThat(module.getPages()).isEmpty();
                    assertThat(module.getItems().get()).containsExactly(
                            InfoItem.of("Store", "JDBC"),
                            InfoItem.of("Timeout", "45 minutes"),
                            InfoItem.builder().label("Table").value("SHOP_SESSIONS").code(true).build(),
                            InfoItem.of("Flush mode", "On save"));
                });
    }

    /**
     * Only the indexed Redis repository can find the sessions of a user, so the card shows
     * which repository the application uses.
     */
    @Test
    void sessionsInRedisAreToldWithTheirNamespaceAndTheKindOfRepository() {
        redisRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.session.data.redis.namespace=shop:sessions", "spring.session.data.redis.flush-mode=immediate")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).containsExactly(
                        InfoItem.of("Store", "Redis"),
                        InfoItem.of("Repository type", "Default"),
                        InfoItem.builder().label("Namespace").value("shop:sessions").code(true).build(),
                        InfoItem.of("Flush mode", "Immediate")));
    }

    /**
     * An application can set up Spring Session itself. The Spring Boot properties then don't
     * describe where its sessions are stored or how long they last, so the card leaves both out.
     */
    @Test
    void onlyTheStoreIsToldWhenTheApplicationSetsSpringSessionUpItself() {
        jdbcRunner
                .withUserConfiguration(OwnSessionConfiguration.class)
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).extracting(item -> item.getLabel())
                        .doesNotContain("Timeout", "Table", "Namespace", "Flush mode", "Repository type").contains("Store"));
    }

    /**
     * An application can use Spring Session without the Spring Boot support for it. The
     * module is still contributed, and shows the store.
     */
    @Test
    void storeIsToldWithoutTheSessionSupportOfSpringBoot() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SessionDevUiModuleAutoConfiguration.class))
                .withUserConfiguration(OwnSessionConfiguration.class)
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader("org.springframework.boot.session"))
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).containsExactly(InfoItem.of("Store", "Memory")));
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        jdbcRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedToAnApplicationWithoutSpringSession() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SessionDevUiModuleAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
        jdbcRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader(Session.class))
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Configuration(proxyBeanMethods = false)
    @EnableSpringHttpSession
    static class OwnSessionConfiguration {

        @Bean
        SessionRepository<?> sessionRepository() {
            return new MapSessionRepository(new java.util.concurrent.ConcurrentHashMap<>());
        }

    }

}
