package io.arconia.dev.ui.modules.data.commons;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import io.arconia.core.annotations.Internal;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.BeanFactoryUtils;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.core.annotation.MergedAnnotation;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.core.annotation.MergedAnnotations.SearchStrategy;
import org.springframework.data.repository.core.RepositoryInformation;
import org.springframework.data.repository.core.support.RepositoryFactoryInformation;
import org.springframework.util.ClassUtils;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The page of a Spring Data module that lists the repositories of the application for one kind
 * of store, each with the entity it manages, the type of its identifier, and the query methods
 * the application declares on it.
 * <p>
 * The repositories of a store are the ones created by the repository factory of that store.
 * What the page shows about each one is what Spring Data itself resolved when it created it.
 */
@Internal
public final class RepositoriesPage {

    private final ListableBeanFactory beanFactory;

    private final Class<?> factoryType;

    /**
     * Creates the page for the repositories created by factories of the given type.
     */
    public RepositoriesPage(ListableBeanFactory beanFactory, Class<?> factoryType) {
        this.beanFactory = beanFactory;
        this.factoryType = factoryType;
    }

    /**
     * The page, as a module adds it.
     */
    public TablePage page() {
        return TablePage.builder()
                .id("repositories")
                .title("Repositories")
                .icon("warehouse")
                .columns("Repository", "Entity", "Identifier type")
                .rows(this::rows)
                .build();
    }

    /**
     * How many repositories the page lists.
     */
    public int count() {
        return BeanFactoryUtils.beanNamesForTypeIncludingAncestors(this.beanFactory, this.factoryType, false, false).length;
    }

    /**
     * The interface of the repository of each entity that has one.
     */
    public Map<Class<?>, Class<?>> byEntity() {
        Map<Class<?>, Class<?>> repositories = new HashMap<>();
        repositories().forEach(repository -> repositories.putIfAbsent(repository.getDomainType(), repository.getRepositoryInterface()));
        return repositories;
    }

    private List<TableRow> rows() {
        List<RepositoryInformation> repositories = new ArrayList<>(repositories());
        repositories.sort(Comparator.comparing(repository -> ClassUtils.getShortName(repository.getRepositoryInterface()),
                String.CASE_INSENSITIVE_ORDER));
        List<TableRow> rows = new ArrayList<>();
        for (RepositoryInformation repository : repositories) {
            Class<?> repositoryInterface = repository.getRepositoryInterface();
            List<InfoItem> details = new ArrayList<>();
            details.add(InfoItem.code("Interface", repositoryInterface.getName()));
            details.add(InfoItem.code("Entity", repository.getDomainType().getName()));
            List<String> extended = Arrays.stream(repositoryInterface.getInterfaces()).map(ClassUtils::getShortName).toList();
            if (!extended.isEmpty()) {
                details.add(InfoItem.code("Extends", extended));
            }
            List<String> queryMethods = repository.getQueryMethods().stream().map(RepositoriesPage::signature).sorted().distinct().toList();
            if (!queryMethods.isEmpty()) {
                details.add(InfoItem.code("Query methods", queryMethods));
            }
            List<String> queries = repository.getQueryMethods().stream()
                    .sorted(Comparator.comparing(RepositoriesPage::signature))
                    .map(RepositoriesPage::declaredQuery)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            if (!queries.isEmpty()) {
                details.add(InfoItem.code("Queries", queries));
            }
            rows.add(TableRow.builder()
                    .id(repositoryInterface.getName())
                    .cells(ClassUtils.getShortName(repositoryInterface), ClassUtils.getShortName(repository.getDomainType()),
                            ClassUtils.getShortName(repository.getIdType()))
                    .details(details)
                    .build());
        }
        return rows;
    }

    /**
     * What Spring Data knows about each repository of the store, from the factories that
     * created them.
     */
    private List<RepositoryInformation> repositories() {
        List<RepositoryInformation> repositories = new ArrayList<>();
        for (String name : BeanFactoryUtils.beanNamesForTypeIncludingAncestors(this.beanFactory, this.factoryType, false, false)) {
            if (this.beanFactory.getBean(name) instanceof RepositoryFactoryInformation<?, ?> factory) {
                repositories.add(factory.getRepositoryInformation());
            }
        }
        return repositories;
    }

    /**
     * The query a method declares with the annotation of its store, appended to the method
     * name, or nothing for a method whose query Spring Data derives from its name. Each store
     * has its own annotation for this, all with the same simple name and the query as their
     * value. The annotation is therefore found by name and not by type, so that this page works
     * for every store. A query written over several lines is joined into one.
     */
    private static @Nullable String declaredQuery(Method method) {
        for (MergedAnnotation<Annotation> annotation : MergedAnnotations.from(method, SearchStrategy.TYPE_HIERARCHY)) {
            Class<? extends Annotation> type = annotation.getType();
            if (type.getSimpleName().equals("Query") && type.getName().startsWith("org.springframework.data.")) {
                String query = annotation.getValue("value", String.class).orElse("");
                if (!query.isBlank()) {
                    return method.getName() + ": " + query.strip().replaceAll("\\s+", " ");
                }
            }
        }
        return null;
    }

    private static String signature(Method method) {
        return method.getName() + Arrays.stream(method.getParameterTypes()).map(ClassUtils::getShortName)
                .collect(Collectors.joining(", ", "(", ")"));
    }

}
