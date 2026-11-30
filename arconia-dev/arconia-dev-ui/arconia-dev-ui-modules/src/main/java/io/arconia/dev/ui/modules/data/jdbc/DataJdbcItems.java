package io.arconia.dev.ui.modules.data.jdbc;

import java.util.List;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.data.jdbc.core.dialect.JdbcDialect;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;

/**
 * What the card of the Spring Data JDBC module shows: the dialect, which is how Spring Data
 * JDBC adapts its SQL to the database of the application. It picks one for the database it
 * finds, so the card is where to check which one it picked, including a dialect that a
 * library adds for a database Spring Data JDBC doesn't support itself.
 */
final class DataJdbcItems {

    private final ListableBeanFactory beanFactory;

    DataJdbcItems(ListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    List<CardItem> items() {
        JdbcDialect dialect = beanFactory.getBeanProvider(JdbcDialect.class).getIfUnique();
        if (dialect == null) {
            return List.of();
        }
        // A dialect can be an anonymous class, which has no simple name.
        Class<?> type = ClassUtils.getUserClass(dialect);
        return List.of(InfoItem.code("Dialect", StringUtils.hasText(type.getSimpleName()) ? type.getSimpleName() : type.getName()));
    }

}
