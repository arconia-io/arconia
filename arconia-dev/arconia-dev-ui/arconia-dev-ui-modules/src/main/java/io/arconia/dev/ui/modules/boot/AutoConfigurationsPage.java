package io.arconia.dev.ui.modules.boot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.condition.ConditionEvaluationReport;
import org.springframework.boot.autoconfigure.condition.ConditionEvaluationReport.ConditionAndOutcome;
import org.springframework.boot.autoconfigure.condition.ConditionEvaluationReport.ConditionAndOutcomes;
import org.springframework.util.ClassUtils;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.StatusLevel;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The page of the Spring Boot module that lists the configurations Spring Boot considered for
 * the application, with whether each one was applied and the conditions that decided it. It
 * shows the content of Spring Boot's conditions report, one row for each class. The conditions
 * of nested classes and methods are in the details of the row.
 */
final class AutoConfigurationsPage {

    static final String MATCHED = "Matched";

    static final String NOT_MATCHED = "Not matched";

    static final String EXCLUDED = "Excluded";

    private static final String CLASS_CONDITIONS = "Conditions";

    private final ConfigurableListableBeanFactory beanFactory;

    AutoConfigurationsPage(ConfigurableListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    TablePage page() {
        return TablePage.builder()
                .id("auto-configurations")
                .title("Auto-configurations")
                .icon("wand-sparkles")
                .columns("Configuration", "State")
                .filterColumn("State")
                .rows(this::rows)
                .build();
    }

    int count() {
        return configurations(ConditionEvaluationReport.get(this.beanFactory)).size();
    }

    /**
     * The configurations by the short name of their class, which is what the table shows.
     */
    private List<TableRow> rows() {
        ConditionEvaluationReport report = ConditionEvaluationReport.get(this.beanFactory);
        List<Map.Entry<String, Configuration>> configurations = new ArrayList<>(configurations(report).entrySet());
        configurations.sort(Comparator.comparing(entry -> ClassUtils.getShortName(entry.getKey()), String.CASE_INSENSITIVE_ORDER));
        List<TableRow> rows = new ArrayList<>();
        configurations.forEach(entry -> {
            String className = entry.getKey();
            Configuration configuration = entry.getValue();
            List<InfoItem> details = new ArrayList<>();
            details.add(InfoItem.code("Class", className));
            configuration.conditions.forEach((where, outcomes) -> details.add(
                    InfoItem.builder().label(where).values(outcomes)
                            .build()));
            rows.add(TableRow.builder()
                    .id(className)
                    .cells(List.of(TableCell.text(ClassUtils.getShortName(className)), TableCell.status(new Status(configuration.state,
                            configuration.state.equals(MATCHED) ? StatusLevel.SUCCESS : StatusLevel.NEUTRAL))))
                    .details(details)
                    .build());
        });
        return rows;
    }

    /**
     * The configurations in the report, by class name. An auto-configuration is applied unless
     * its own conditions reject it. The conditions of its nested classes and methods only
     * decide about those parts.
     * <p>
     * The report also has classes that are not auto-configurations. An auto-configuration
     * imports them to hold alternative configurations to choose from, such as one for each
     * connection pool. Such a class has no conditions of its own and is only known through what
     * it contains, so it counts as matched when one of those parts is.
     */
    private static Map<String, Configuration> configurations(ConditionEvaluationReport report) {
        Map<String, Configuration> configurations = new TreeMap<>();
        Set<String> decided = new HashSet<>(report.getUnconditionalClasses());
        report.getUnconditionalClasses().forEach(className -> configurations.put(className, new Configuration()));
        Set<String> matchedParts = new HashSet<>();
        report.getConditionAndOutcomesBySource().forEach((source, outcomes) -> {
            String className = topLevelClassName(source);
            Configuration configuration = configurations.computeIfAbsent(className, key -> new Configuration());
            boolean classItself = source.equals(className);
            if (classItself) {
                decided.add(className);
                if (!outcomes.isFullMatch()) {
                    configuration.state = NOT_MATCHED;
                }
            } else if (outcomes.isFullMatch()) {
                matchedParts.add(className);
            }
            configuration.conditions.put(classItself ? CLASS_CONDITIONS : source.substring(className.length() + 1), messages(outcomes));
        });
        configurations.forEach((className, configuration) -> {
            if (!decided.contains(className) && !matchedParts.contains(className)) {
                configuration.state = NOT_MATCHED;
            }
        });
        report.getExclusions().forEach(className -> configurations.computeIfAbsent(className, key -> new Configuration()).state = EXCLUDED);
        return configurations;
    }

    private static List<String> messages(ConditionAndOutcomes outcomes) {
        List<String> messages = new ArrayList<>();
        for (ConditionAndOutcome outcome : outcomes) {
            String message = outcome.getOutcome().getMessage();
            messages.add((outcome.getOutcome().isMatch() ? "Matched: " : "Did not match: ")
                    + ((message != null && !message.isBlank()) ? message : ClassUtils.getShortName(outcome.getCondition().getClass())));
        }
        return messages;
    }

    /**
     * The name of the class that a source of the report belongs to. The source is a class name,
     * possibly of a nested class, possibly followed by the name of one of its methods.
     */
    private static String topLevelClassName(String source) {
        int nested = source.indexOf('$');
        int method = source.indexOf('#');
        int end = (nested >= 0 && (method < 0 || nested < method)) ? nested : method;
        return (end >= 0) ? source.substring(0, end) : source;
    }

    private static final class Configuration {

        private String state = MATCHED;

        private final Map<String, List<String>> conditions = new TreeMap<>((first, second) -> {
            // The conditions of the class itself come before those of its nested classes and
            // methods.
            if (first.equals(second)) {
                return 0;
            }
            if (first.equals(CLASS_CONDITIONS)) {
                return -1;
            }
            return second.equals(CLASS_CONDITIONS) ? 1 : first.compareTo(second);
        });

    }

}
