package io.arconia.openfeature.provider.properties.autoconfigure.devui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.openfeature.context.EvaluationContextAttributes;
import io.arconia.openfeature.provider.properties.FlagCondition;
import io.arconia.openfeature.provider.properties.FlagCondition.ApplicationVersionCondition;
import io.arconia.openfeature.provider.properties.FlagCondition.AttributeCondition;
import io.arconia.openfeature.provider.properties.FlagCondition.PeriodCondition;
import io.arconia.openfeature.provider.properties.FlagDefinition;
import io.arconia.openfeature.provider.properties.FlagDefinition.BooleanFlag;
import io.arconia.openfeature.provider.properties.FlagDefinition.ValueFlag;
import io.arconia.openfeature.provider.properties.PropertiesFeatureProvider;

/**
 * The page that lists the feature flags defined in the configuration of the application.
 * <p>
 * Whether a flag is on depends on the context of each evaluation, so the page shows how a
 * flag is defined, not what it evaluates to.
 */
final class FeatureFlagsPage {

    private static final String NO_CONDITIONS = "None";

    private final PropertiesFeatureProvider provider;

    FeatureFlagsPage(PropertiesFeatureProvider provider) {
        this.provider = provider;
    }

    TablePage page() {
        return TablePage.builder()
                .id("properties-flags")
                .title("Flags in properties")
                .icon("flag")
                .columns("Key", "Type", "State", "Value", "Conditions")
                .copyColumn("Key")
                .rows(this::rows)
                .build();
    }

    int count() {
        return provider.getFlags().size();
    }

    private List<TableRow> rows() {
        // Keys that differ only in case are different flags.
        return provider.getFlags().entrySet().stream()
                .sorted(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder())))
                .map(entry -> row(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static TableRow row(String key, FlagDefinition flag) {
        List<InfoItem> details = flag.conditions().stream().map(FeatureFlagsPage::describe).toList();
        List<String> conditions = details.stream().map(InfoItem::getLabel).toList();
        return TableRow.builder()
                .id(key)
                .cells(List.of(
                        TableCell.code(key),
                        TableCell.badge(switch (flag) {
                            case BooleanFlag booleanFlag -> "Boolean";
                            case ValueFlag valueFlag -> "Value";
                        }),
                        TableCell.status(flag.enabled() ? Status.success("Enabled") : Status.neutral("Disabled")),
                        TableCell.code(flag instanceof ValueFlag valueFlag ? valueFlag.value() : null),
                        TableCell.text(conditions.isEmpty() ? NO_CONDITIONS : String.join(", ", conditions))))
                .details(details)
                .build();
    }

    /**
     * A condition in words: what it looks at, and the values it holds for.
     */
    private static InfoItem describe(FlagCondition condition) {
        return switch (condition) {
            case AttributeCondition attribute -> {
                List<String> values = new ArrayList<>(attribute.values());
                values.sort(String.CASE_INSENSITIVE_ORDER);
                String label = EvaluationContextAttributes.TENANT_ID.equals(attribute.name()) ? "Tenants" : "Attribute " + attribute.name();
                yield InfoItem.code(label, values);
            }
            case ApplicationVersionCondition version -> InfoItem.of("Application versions", range(version.from(), version.until()));
            case PeriodCondition period -> InfoItem.of("Period", range(period.from(), period.until()));
        };
    }

    private static String range(@Nullable Object from, @Nullable Object until) {
        if (from != null && until != null) {
            return "From %s until %s".formatted(from, until);
        }
        return from != null ? "From " + from : "Until " + until;
    }

}
