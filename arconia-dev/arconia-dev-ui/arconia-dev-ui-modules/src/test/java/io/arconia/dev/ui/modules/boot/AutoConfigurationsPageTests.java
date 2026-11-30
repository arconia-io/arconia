package io.arconia.dev.ui.modules.boot;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.autoconfigure.condition.ConditionEvaluationReport;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.context.annotation.Condition;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link AutoConfigurationsPage}.
 */
class AutoConfigurationsPageTests {

    private static final String DATA_SOURCE = "com.example.jdbc.DataSourceAutoConfiguration";

    private static final String MONGO = "com.example.mongo.MongoAutoConfiguration";

    private static final String AOP = "com.example.aop.AopAutoConfiguration";

    private static final String GSON = "com.example.gson.GsonAutoConfiguration";

    private static final String ADMIN = "com.example.admin.AdminAutoConfiguration";

    private static final String POOLS = "com.example.jdbc.DataSourceConfiguration";

    private static final String CONVERTERS = "com.example.http.HttpMessageConvertersConfiguration";

    private static final Condition condition = (context, metadata) -> true;

    private final DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();

    private final AutoConfigurationsPage autoConfigurations = new AutoConfigurationsPage(this.beanFactory);

    private final TablePage page = this.autoConfigurations.page();

    @BeforeEach
    void recordConditions() {
        ConditionEvaluationReport report = ConditionEvaluationReport.get(this.beanFactory);
        report.recordEvaluationCandidates(List.of(DATA_SOURCE, MONGO, AOP, GSON, ADMIN));
        report.recordConditionEvaluation(DATA_SOURCE, condition, ConditionOutcome.match("@ConditionalOnClass found required class 'javax.sql.DataSource'"));
        report.recordConditionEvaluation(DATA_SOURCE + "$PooledConfiguration", condition, ConditionOutcome.match("found a pool"));
        report.recordConditionEvaluation(DATA_SOURCE + "$PooledConfiguration#dataSource", condition,
                ConditionOutcome.noMatch("@ConditionalOnMissingBean found a bean of type 'javax.sql.DataSource'"));
        report.recordConditionEvaluation(DATA_SOURCE + "#initializer", condition, ConditionOutcome.match(""));
        report.recordConditionEvaluation(MONGO, condition,
                ConditionOutcome.noMatch("@ConditionalOnClass did not find required class 'com.mongodb.MongoClient'"));
        report.recordConditionEvaluation(MONGO, condition, ConditionOutcome.match("@ConditionalOnBooleanProperty is on"));
        report.recordConditionEvaluation(GSON + "#gson", condition, ConditionOutcome.noMatch("already there"));
        report.recordConditionEvaluation(POOLS + "$Hikari", condition, ConditionOutcome.match("found HikariCP"));
        report.recordConditionEvaluation(POOLS + "$Tomcat", condition, ConditionOutcome.noMatch("did not find the Tomcat pool"));
        report.recordConditionEvaluation(CONVERTERS + "$Jackson", condition, ConditionOutcome.noMatch("did not find Jackson"));
        report.recordConditionEvaluation(CONVERTERS + "$Gson", condition, ConditionOutcome.noMatch("did not find Gson"));
        report.recordExclusions(List.of(ADMIN));
    }

    @Test
    void pageListsTheConfigurationsByTheirState() {
        assertThat(this.page.getId()).isEqualTo("auto-configurations");
        assertThat(this.page.getColumns()).containsExactly("Configuration", "State");
        assertThat(this.page.getFilterColumn()).isEqualTo("State");
        assertThat(this.page.getRows().get()).extracting(TableRow::getId).containsExactly(ADMIN, AOP, DATA_SOURCE, POOLS, GSON, CONVERTERS, MONGO);
        assertThat(this.autoConfigurations.count()).isEqualTo(7);
    }

    @Test
    void classWhoseConditionsAllMatchIsMatched() {
        assertThat(texts(row(DATA_SOURCE))).containsExactly("DataSourceAutoConfiguration", "Matched");
    }

    @Test
    void classWithOneConditionThatDoesNotMatchIsNotMatched() {
        assertThat(texts(row(MONGO))).containsExactly("MongoAutoConfiguration", "Not matched");
        assertThat(detail(row(MONGO), "Conditions")).containsExactly(
                "Did not match: @ConditionalOnClass did not find required class 'com.mongodb.MongoClient'",
                "Matched: @ConditionalOnBooleanProperty is on");
    }

    @Test
    void classWithoutConditionsIsMatched() {
        assertThat(texts(row(AOP))).containsExactly("AopAutoConfiguration", "Matched");
        assertThat(row(AOP).getDetails()).extracting(InfoItem::getLabel).containsExactly("Class");
    }

    @Test
    void classIsMatchedWhateverTheConditionsOfWhatItContains() {
        assertThat(texts(row(GSON))).containsExactly("GsonAutoConfiguration", "Matched");
        assertThat(detail(row(GSON), "gson")).containsExactly("Did not match: already there");
    }

    /**
     * A class that an auto-configuration imports only to hold alternative configurations has
     * no conditions of its own. It counts as matched when one of those configurations matches.
     */
    @Test
    void classThatIsNotAnAutoConfigurationIsMatchedWhenOneOfItsPartsIs() {
        assertThat(texts(row(POOLS))).containsExactly("DataSourceConfiguration", "Matched");
        assertThat(texts(row(CONVERTERS))).containsExactly("HttpMessageConvertersConfiguration", "Not matched");
        assertThat(detail(row(CONVERTERS), "Gson")).containsExactly("Did not match: did not find Gson");
    }

    @Test
    void excludedClassSaysSo() {
        assertThat(texts(row(ADMIN))).containsExactly("AdminAutoConfiguration", "Excluded");
    }

    @Test
    void detailsTellTheConditionsOfTheClassAndOfWhatItContains() {
        TableRow row = row(DATA_SOURCE);

        assertThat(row.getDetails()).extracting(InfoItem::getLabel)
                .containsExactly("Class", "Conditions", "PooledConfiguration", "PooledConfiguration#dataSource", "initializer");
        assertThat(detail(row, "Class")).containsExactly(DATA_SOURCE);
        assertThat(detail(row, "Conditions")).containsExactly("Matched: @ConditionalOnClass found required class 'javax.sql.DataSource'");
        assertThat(detail(row, "PooledConfiguration#dataSource"))
                .containsExactly("Did not match: @ConditionalOnMissingBean found a bean of type 'javax.sql.DataSource'");
        assertThat(detail(row, "initializer")).singleElement().asString().startsWith("Matched: ");
    }

    private TableRow row(String id) {
        return this.page.getRows().get().stream().filter(row -> row.getId().equals(id)).findFirst().orElseThrow();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(cell -> cell.text()).toList();
    }

    private static List<String> detail(TableRow row, String label) {
        return row.getDetails().stream().filter(item -> item.getLabel().equals(label)).findFirst().orElseThrow().getValues();
    }

}
