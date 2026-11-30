package io.arconia.dev.ui.modules.boot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The page of the Spring Boot module that lists the beans of the application, each with its
 * type and whether the application or one of its libraries defines it. Beans that Spring uses
 * internally are left out.
 */
final class BeansPage {

    private final ConfigurableListableBeanFactory beanFactory;

    BeansPage(ConfigurableListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    TablePage page() {
        return TablePage.builder()
                .id("beans")
                .title("Beans")
                .icon("bean")
                .columns("Bean", "Type", "Defined by")
                .filterColumn("Defined by")
                .rows(this::rows)
                .build();
    }

    /**
     * How many beans the page lists, without inspecting each of them.
     */
    int count() {
        return (int) Arrays.stream(this.beanFactory.getBeanDefinitionNames())
                .filter(name -> isListed(this.beanFactory.getBeanDefinition(name)))
                .count();
    }

    private List<TableRow> rows() {
        ConfigurableListableBeanFactory beanFactory = this.beanFactory;
        Origins origins = new Origins(beanFactory);
        String[] names = beanFactory.getBeanDefinitionNames().clone();
        Arrays.sort(names, String.CASE_INSENSITIVE_ORDER);
        List<TableRow> rows = new ArrayList<>();
        for (String name : names) {
            BeanDefinition definition = beanFactory.getBeanDefinition(name);
            if (!isListed(definition)) {
                continue;
            }
            Class<?> type = userType(beanFactory, name);
            rows.add(TableRow.builder()
                    .id(name)
                    .cells(name, (type != null) ? type.getName() : "", origins.of(definedBy(beanFactory, definition, type)))
                    .details(details(beanFactory, name, definition, type))
                    .build());
        }
        return rows;
    }

    /**
     * The name of the class that defines a bean: the configuration class whose method creates
     * it, or else the bean's own class. A method is usually called on the configuration bean.
     * A static method is not, and its definition names the configuration class itself.
     */
    private static @Nullable String definedBy(ConfigurableListableBeanFactory beanFactory, BeanDefinition definition, @Nullable Class<?> type) {
        if (definition.getFactoryBeanName() != null) {
            Class<?> configurationType = userType(beanFactory, definition.getFactoryBeanName());
            return (configurationType != null) ? configurationType.getName() : null;
        }
        if (definition.getFactoryMethodName() != null && definition.getBeanClassName() != null) {
            return definition.getBeanClassName();
        }
        return (type != null) ? type.getName() : null;
    }

    private static List<InfoItem> details(ConfigurableListableBeanFactory beanFactory, String name, BeanDefinition definition, @Nullable Class<?> type) {
        List<InfoItem> details = new ArrayList<>();
        // The type is a class, shown as code like on the other pages. It is often too long for
        // its column, so the details show it in full.
        if (type != null) {
            details.add(InfoItem.code("Type", type.getName()));
        }
        details.add(InfoItem.builder().label("Scope").value(StringUtils.hasText(definition.getScope()) ? definition.getScope() : "singleton").build());
        if (definition.isLazyInit()) {
            details.add(InfoItem.builder().label("Created").value("When first needed").build());
        }
        if (StringUtils.hasText(definition.getResourceDescription())) {
            details.add(InfoItem.builder().label("Defined in").value(definition.getResourceDescription()).build());
        }
        String[] dependencies = beanFactory.getDependenciesForBean(name);
        if (dependencies.length > 0) {
            details.add(InfoItem.code("Depends on", Arrays.asList(dependencies)));
        }
        String[] aliases = beanFactory.getAliases(name);
        if (aliases.length > 0) {
            details.add(InfoItem.code("Also known as", Arrays.asList(aliases)));
        }
        return details;
    }

    private static boolean isListed(BeanDefinition definition) {
        return definition.getRole() != BeanDefinition.ROLE_INFRASTRUCTURE;
    }

    /**
     * The type of a bean as the application wrote it, not the class Spring generated from it,
     * when the type can be found without creating the bean. A bean that is a lambda has a class
     * generated by the JVM, with a meaningless name. In that case the type is the one its
     * definition declares, which is the return type of the method that defines it.
     */
    private static @Nullable Class<?> userType(ConfigurableListableBeanFactory beanFactory, String name) {
        try {
            Class<?> type = beanFactory.getType(name, false);
            if (type != null && type.isHidden()) {
                Class<?> declaredType = beanFactory.getMergedBeanDefinition(name).getResolvableType().resolve();
                if (declaredType != null) {
                    return declaredType;
                }
            }
            return (type != null) ? ClassUtils.getUserClass(type) : null;
        } catch (RuntimeException | LinkageError ex) {
            return null;
        }
    }

}
