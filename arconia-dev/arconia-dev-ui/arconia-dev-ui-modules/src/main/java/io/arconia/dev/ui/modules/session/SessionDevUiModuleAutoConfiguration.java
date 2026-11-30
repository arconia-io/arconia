package io.arconia.dev.ui.modules.session;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the Spring Session module to the Dev UI.
 */
@AutoConfiguration(afterName = { "org.springframework.boot.session.autoconfigure.SessionAutoConfiguration",
        "org.springframework.boot.session.data.redis.autoconfigure.SessionDataRedisAutoConfiguration",
        "org.springframework.boot.session.jdbc.autoconfigure.JdbcSessionAutoConfiguration" })
@ConditionalOnDevMode
@ConditionalOnClass({ Session.class, SessionRepository.class })
@ConditionalOnBean(SessionRepository.class)
@Incubating
public final class SessionDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule sessionDevUiModule(ConfigurableListableBeanFactory beanFactory) {
        SessionItems sessions = new SessionItems(beanFactory);
        return DevUiModule.builder()
                .id("spring-session")
                .title("Spring Session")
                .description("Spring Session manages user sessions in an external data store, making clustered sessions independent of the web server.")
                .icon("cookie")
                .documentation("https://docs.spring.io/spring-session/reference/")
                .propertiesPrefix("spring.session")
                .library("Spring Session", Session.class)
                .items(sessions::items)
                .build();
    }

}
