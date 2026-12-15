package io.arconia.openfeature.provider.unleash.autoconfigure.devui;

import java.util.Comparator;
import java.util.List;

import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.openfeature.provider.unleash.UnleashFeatureProvider;
import io.arconia.openfeature.provider.unleash.UnleashFlag;

/**
 * The page that lists the feature flags the provider last received from Unleash.
 * <p>
 * Whether a flag is on depends on its strategies and on the context of each evaluation, so
 * the page shows what Unleash sent, not what a flag evaluates to.
 */
final class UnleashFlagsPage {

    private final UnleashFeatureProvider provider;

    UnleashFlagsPage(UnleashFeatureProvider provider) {
        this.provider = provider;
    }

    TablePage page() {
        return TablePage.builder()
                .id("unleash-flags")
                .title("Flags in Unleash")
                .icon("flag")
                .columns("Name", "Project", "Type", "State")
                .copyColumn("Name")
                .rows(this::rows)
                .build();
    }

    int count() {
        return provider.getFlags().size();
    }

    private List<TableRow> rows() {
        return provider.getFlags().stream()
                .sorted(Comparator.comparing(UnleashFlag::name, String.CASE_INSENSITIVE_ORDER))
                .map(UnleashFlagsPage::row)
                .toList();
    }

    private static TableRow row(UnleashFlag flag) {
        return TableRow.builder()
                .id(flag.name())
                .cells(List.of(
                        TableCell.code(flag.name()),
                        TableCell.text(flag.project()),
                        flag.type() != null ? TableCell.badge(flag.type()) : TableCell.text(null),
                        TableCell.status(flag.enabled() ? Status.success("Enabled") : Status.neutral("Disabled"))))
                .build();
    }

}
