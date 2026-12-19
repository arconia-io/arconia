package io.arconia.data.jdbc.sqlite.dialect;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.data.jdbc.core.dialect.JdbcDialect;
import org.springframework.data.relational.core.dialect.Dialect;
import org.springframework.data.relational.core.dialect.RenderContextFactory;
import org.springframework.data.relational.core.sql.Column;
import org.springframework.data.relational.core.sql.IdentifierProcessing;
import org.springframework.data.relational.core.sql.Insert;
import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.core.sql.OrderByField;
import org.springframework.data.relational.core.sql.Select;
import org.springframework.data.relational.core.sql.StatementBuilder;
import org.springframework.data.relational.core.sql.Table;
import org.springframework.data.relational.core.sql.render.NamingStrategies;
import org.springframework.data.relational.core.sql.render.SqlRenderer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link JdbcSqliteDialect}.
 * <p>
 * The converters the dialect contributes, and the SQL it renders, are also covered against a
 * real database by {@link JdbcSqliteDialectIT}.
 */
class JdbcSqliteDialectTests {

    private final JdbcSqliteDialect dialect = JdbcSqliteDialect.INSTANCE;

    @Test
    void shouldQuoteIdentifiersUsingDoubleQuotes() {
        IdentifierProcessing identifierProcessing = dialect.getIdentifierProcessing();

        assertThat(identifierProcessing.quote("abc")).isEqualTo("\"abc\"");
    }

    @Test
    void shouldPreserveIdentifierCasing() {
        IdentifierProcessing identifierProcessing = dialect.getIdentifierProcessing();

        assertThat(identifierProcessing.standardizeLetterCase("MixedCase")).isEqualTo("MixedCase");
    }

    @Test
    void shouldNotSupportSequences() {
        assertThat(dialect.getIdGeneration().sequencesSupported()).isFalse();
    }

    @Test
    void shouldNotSupportSingleQueryLoading() {
        assertThat(dialect.supportsSingleQueryLoading()).isFalse();
    }

    @Test
    void shouldNotSupportArrays() {
        assertThat(dialect.getArraySupport().isSupported()).isFalse();
    }

    @Nested
    class Rendering {

        private final Table table = Table.create("foo");

        @Test
        void shouldRenderLimit() {
            Select select = StatementBuilder.select(table.asterisk()).from(table).limit(10).build();

            assertThat(render(select)).isEqualTo("SELECT foo.* FROM foo LIMIT 10");
        }

        @Test
        void shouldRenderOffsetWithoutLimit() {
            Select select = StatementBuilder.select(table.asterisk()).from(table).offset(5).build();

            assertThat(render(select)).isEqualTo("SELECT foo.* FROM foo LIMIT -1 OFFSET 5");
        }

        @Test
        void shouldRenderLimitAndOffset() {
            Select select = StatementBuilder.select(table.asterisk()).from(table).limit(10).offset(5).build();

            assertThat(render(select)).isEqualTo("SELECT foo.* FROM foo LIMIT 10 OFFSET 5");
        }

        @Test
        void shouldRenderNoLockClause() {
            Select select = StatementBuilder.select(table.asterisk()).from(table).limit(10)
                    .lock(LockMode.PESSIMISTIC_WRITE).build();

            assertThat(render(select)).isEqualTo("SELECT foo.* FROM foo LIMIT 10");
        }

        @Test
        void shouldRenderNullOrdering() {
            Column bar = table.column("bar");
            Select select = StatementBuilder.select(table.asterisk()).from(table)
                    .orderBy(OrderByField.from(bar).withNullHandling(Sort.NullHandling.NULLS_LAST)).build();

            assertThat(render(select)).isEqualTo("SELECT foo.* FROM foo ORDER BY foo.bar NULLS LAST");
        }

        @Test
        void shouldRenderInsertOfDefaultValues() {
            Insert insert = StatementBuilder.insert().into(table).build();

            assertThat(SqlRenderer.create(renderContextFactory().createRenderContext()).render(insert))
                    .isEqualTo("INSERT INTO foo DEFAULT VALUES");
        }

        private String render(Select select) {
            return SqlRenderer.create(renderContextFactory().createRenderContext()).render(select);
        }

        private RenderContextFactory renderContextFactory() {
            RenderContextFactory factory = new RenderContextFactory(dialect);
            factory.setNamingStrategy(NamingStrategies.asIs());
            return factory;
        }

    }

    /**
     * Spring Data adds methods to its dialect contract over time, with defaults that may not suit
     * SQLite. A method that isn't listed here fails the test until someone decides whether the
     * dialect needs its own implementation, and adds the method to the list.
     */
    @Nested
    class DialectContract {

        private static final Set<String> REVIEWED_METHODS = Set.of(
                // Implemented by the dialect.
                "getConverters", "getIdGeneration", "getIdentifierProcessing", "getInsertRenderContext",
                "getUpsertRenderContext", "limit", "lock", "supportsSingleQueryLoading",
                // Inherited, and right for SQLite.
                "createSqlType", "getArraySupport", "getExistsFunction", "getLikeEscaper", "getName",
                "getSelectContext", "orderByNullHandling", "simpleTypes");

        @Test
        void shouldHaveReviewedEveryDialectMethod() {
            Set<String> methods = Stream.of(Dialect.class, JdbcDialect.class)
                    .flatMap(type -> Arrays.stream(type.getDeclaredMethods()))
                    .filter(method -> !Modifier.isStatic(method.getModifiers()) && !method.isSynthetic()
                            && !Modifier.isPrivate(method.getModifiers()))
                    .map(Method::getName)
                    .collect(Collectors.toSet());

            assertThat(methods).containsExactlyInAnyOrderElementsOf(REVIEWED_METHODS);
        }

    }

}
