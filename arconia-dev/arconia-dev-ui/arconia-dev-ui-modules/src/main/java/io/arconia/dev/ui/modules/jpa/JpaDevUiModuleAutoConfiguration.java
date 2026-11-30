package io.arconia.dev.ui.modules.jpa;

import jakarta.persistence.EntityManagerFactory;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.util.ClassUtils;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the JPA module to the Dev UI.
 */
@AutoConfiguration(afterName = "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration")
@ConditionalOnDevMode
@ConditionalOnClass({ EntityManagerFactory.class, LocalContainerEntityManagerFactoryBean.class })
@ConditionalOnBean(EntityManagerFactory.class)
@Incubating
public final class JpaDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule jpaDevUiModule(ConfigurableListableBeanFactory beanFactory) {
        ClassLoader classLoader = beanFactory.getBeanClassLoader();
        boolean hibernate = ClassUtils.isPresent(HibernateMappings.SESSION_FACTORY_TYPE, classLoader);
        JpaItems jpa = new JpaItems(beanFactory, hibernate);
        JpaEntitiesPage entities = new JpaEntitiesPage(beanFactory, null);
        JpaSchemaPage schema = new JpaSchemaPage(beanFactory);
        DevUiModule.Builder module = DevUiModule.builder()
                .id("jpa")
                .title("JPA")
                .description("The Jakarta Persistence API (JPA) is a standard technology to map objects to relational databases, with Hibernate as the default provider.")
                .icon("shapes")
                .documentation("https://docs.spring.io/spring-boot/reference/data/sql.html")
                .propertiesPrefix("spring.jpa")
                .items(jpa::items)
                .page(entities.page(), entities::count)
                .page(schema.page());
        if (hibernate) {
            module.library("Hibernate", ClassUtils.resolveClassName(HibernateMappings.SESSION_FACTORY_TYPE, classLoader));
        }
        return module.build();
    }

}
