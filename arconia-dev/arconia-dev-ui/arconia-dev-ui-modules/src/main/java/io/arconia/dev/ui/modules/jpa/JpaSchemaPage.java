package io.arconia.dev.ui.modules.jpa;

import java.io.StringWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import jakarta.persistence.spi.PersistenceProvider;
import jakarta.persistence.spi.PersistenceUnitInfo;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The page of the JPA module that shows the schema the entities of the application map to: the
 * statements that create it, the ones that drop it, and the ones that would bring the current
 * database in line with it, as the JPA provider writes them for the database of the
 * application. They are the starting point for a migration.
 * <p>
 * The provider generates the scripts the way the JPA specification defines, for the persistence
 * unit of each entity manager factory and with its settings. It is told to write the scripts
 * and leave the database alone, whatever the application has it do to the schema at startup.
 * Generating them means reading the mappings again, which takes a moment, so it happens when
 * the page is shown and not for the card.
 * <p>
 * The update script is not part of the specification. Hibernate writes it, and another provider
 * leaves it out or refuses, in which case the page fails with an error.
 */
final class JpaSchemaPage {

    static final String CREATE = "Create";

    static final String DROP = "Drop";

    static final String UPDATE = "Update";

    private static final String SCRIPTS_ACTION = "jakarta.persistence.schema-generation.scripts.action";

    private static final String CREATE_TARGET = "jakarta.persistence.schema-generation.scripts.create-target";

    private static final String DROP_TARGET = "jakarta.persistence.schema-generation.scripts.drop-target";

    /**
     * The settings that make a provider change the database schema, under the names of the
     * specification and of Hibernate. Both are turned off while the scripts are generated.
     */
    private static final List<String> DATABASE_ACTIONS = List.of("jakarta.persistence.schema-generation.database.action",
            "hibernate.hbm2ddl.auto");

    /**
     * The settings that name the script an application loads its data with, under the names of
     * the specification and of Hibernate. A provider adds that script to the statements that
     * create the schema, so both are removed while the scripts are generated.
     */
    private static final List<String> LOAD_SCRIPTS = List.of("jakarta.persistence.sql-load-script-source", "hibernate.hbm2ddl.import_files");

    /**
     * The setting that makes Hibernate leave out the script it loads when none is named.
     */
    private static final String SKIP_DEFAULT_LOAD_SCRIPT = "hibernate.hbm2ddl.skip_default_import_file";

    /**
     * The setting that makes Hibernate format a statement over several lines, which an
     * application often turns on during development. It is turned off while the scripts are
     * generated, since statements are separated by line.
     */
    private static final String FORMAT_SQL = "hibernate.format_sql";

    private final ListableBeanFactory beanFactory;

    private volatile @Nullable List<Statement> statements;

    JpaSchemaPage(ListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    TablePage page() {
        return TablePage.builder()
                .id("schema")
                .title("Schema")
                .icon("file-code")
                .columns("Statement", "Script")
                .filterColumn("Script")
                .copyColumn("Statement")
                .rows(this::rows)
                .build();
    }

    /**
     * The statement comes first, since the first column of a table is shown in full. The
     * statements can be copied together, which gives the whole script when one script is
     * selected.
     */
    private List<TableRow> rows() {
        List<Statement> statements = statements();
        boolean several = statements.stream().map(Statement::unit).distinct().count() > 1;
        List<TableRow> rows = new ArrayList<>();
        for (Statement statement : statements) {
            rows.add(TableRow.builder()
                    .id(rows.size() + " " + statement.script())
                    // The script is a badge, which keeps its column narrow and leaves room for
                    // the statement.
                    .cells(List.of(TableCell.code(statement.sql()), TableCell.badge(statement.script())))
                    .details(several ? List.of(InfoItem.code("Persistence unit", statement.unit())) : List.of())
                    .build());
        }
        return rows;
    }

    /**
     * The statements that would bring the database in line with the entities come first, since
     * they are what remains to be done. They depend on the current state of the database, so
     * they are generated each time, while the create and drop statements are generated once.
     */
    private List<Statement> statements() {
        List<Statement> written = this.statements;
        if (written == null) {
            written = write(Map.of(CREATE, "create", DROP, "drop"));
            this.statements = written;
        }
        List<Statement> statements = new ArrayList<>(write(Map.of(UPDATE, "update")));
        statements.addAll(written);
        return statements;
    }

    /**
     * Has the provider of each persistence unit write the given scripts, each named after the
     * action the provider writes it for. Each script is generated separately, so that the
     * output for one action is not mixed with another.
     */
    private List<Statement> write(Map<String, String> scripts) {
        List<Statement> statements = new ArrayList<>();
        new TreeMap<>(this.beanFactory.getBeansOfType(LocalContainerEntityManagerFactoryBean.class, false, false)).values().forEach(factory -> {
            PersistenceProvider provider = factory.getPersistenceProvider();
            PersistenceUnitInfo unit = factory.getPersistenceUnitInfo();
            if (provider == null || unit == null) {
                return;
            }
            new TreeMap<>(scripts).forEach((script, action) -> {
                StringWriter target = new StringWriter();
                Map<String, Object> settings = new HashMap<>(factory.getJpaPropertyMap());
                DATABASE_ACTIONS.forEach(setting -> settings.put(setting, "none"));
                settings.put(FORMAT_SQL, "false");
                LOAD_SCRIPTS.forEach(settings::remove);
                settings.put(SKIP_DEFAULT_LOAD_SCRIPT, "true");
                settings.put(SCRIPTS_ACTION, action);
                // Drop statements go to their own target, and everything else to the create
                // target.
                settings.put(DROP.equals(script) ? DROP_TARGET : CREATE_TARGET, target);
                provider.generateSchema(unit, settings);
                target.toString().lines().map(String::strip).filter(line -> !line.isEmpty())
                        .forEach(line -> statements.add(new Statement(unit.getPersistenceUnitName(), script, line)));
            });
        });
        return List.copyOf(statements);
    }

    private record Statement(String unit, String script, String sql) {
    }

}
