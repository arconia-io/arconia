package io.arconia.openfeature.provider;

import java.util.List;

import dev.openfeature.sdk.FeatureProvider;

import org.junit.jupiter.api.Test;

import io.arconia.openfeature.TestFeatureProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link FeatureProviderSelector}.
 */
class FeatureProviderSelectorTests {

    private final FeatureProvider first = new TestFeatureProvider("first");

    private final FeatureProvider second = new TestFeatureProvider("second");

    @Test
    void whenNoProviderAvailableThenNoneIsSelected() {
        assertThat(FeatureProviderSelector.select(List.of(), List.of())).isEmpty();
    }

    @Test
    void whenSingleProviderAvailableThenItIsSelected() {
        assertThat(FeatureProviderSelector.select(List.of(first), List.of())).containsExactly(first);
    }

    @Test
    void whenSeveralProvidersAvailableAndNoneSelectedThenThrow() {
        assertThatThrownBy(() -> FeatureProviderSelector.select(List.of(first, second), List.of()))
                .isInstanceOfSatisfying(FeatureProviderSelectionException.class, ex -> {
                    assertThat(ex).hasMessage("Several OpenFeature providers are available and none is selected");
                    assertThat(ex.getAvailableProviders()).containsExactly("first", "second");
                    assertThat(ex.getSelectedProviders()).isEmpty();
                });
    }

    @Test
    void whenOneProviderSelectedThenItIsTheOnlyOne() {
        assertThat(FeatureProviderSelector.select(List.of(first, second), List.of("second"))).containsExactly(second);
    }

    @Test
    void whenSeveralProvidersSelectedThenTheyKeepTheSelectedOrder() {
        assertThat(FeatureProviderSelector.select(List.of(first, second), List.of("second", "first", "second"))).containsExactly(second, first);
    }

    @Test
    void whenSelectedProviderNotAvailableThenThrow() {
        assertThatThrownBy(() -> FeatureProviderSelector.select(List.of(first), List.of("other")))
                .isInstanceOfSatisfying(FeatureProviderSelectionException.class, ex -> {
                    assertThat(ex).hasMessage("The selected OpenFeature provider 'other' is not available");
                    assertThat(ex.getAvailableProviders()).containsExactly("first");
                    assertThat(ex.getSelectedProviders()).containsExactly("other");
                });
    }

    @Test
    void whenTwoProvidersShareANameThenThrow() {
        assertThatThrownBy(() -> FeatureProviderSelector.select(List.of(first, new TestFeatureProvider("first")), List.of()))
                .isInstanceOf(FeatureProviderSelectionException.class)
                .hasMessage("Several OpenFeature providers are named 'first'");
    }

    @Test
    void whenProviderHasNoNameThenThrow() {
        assertThatThrownBy(() -> FeatureProviderSelector.getName(new TestFeatureProvider(" ")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("has no name in its metadata");
    }

}
