package io.arconia.openfeature.autoconfigure.devui;

import java.util.ArrayList;
import java.util.List;

import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.Metadata;
import dev.openfeature.sdk.NoOpProvider;
import dev.openfeature.sdk.OpenFeatureAPI;
import dev.openfeature.sdk.ProviderState;


import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.openfeature.provider.CompositeFeatureProvider;

/**
 * What the Dev UI shows about OpenFeature in the application. Everything is read from the
 * OpenFeature API each time it is shown, so the state is the current one.
 */
final class OpenFeatureDevUi {

    private final OpenFeatureAPI api;

    OpenFeatureDevUi(OpenFeatureAPI api) {
        this.api = api;
    }

    /**
     * Whether the provider serves feature flags, so that a provider that doesn't is visible
     * without opening the card.
     */
    Status status() {
        if (hasNoProvider()) {
            return Status.neutral("No provider");
        }
        return switch (state()) {
            case READY -> Status.success("Ready");
            case STALE -> Status.warning("Stale");
            case NOT_READY -> Status.neutral("Not ready");
            case ERROR -> Status.error("Error");
            case FATAL -> Status.error("Fatal error");
        };
    }

    List<CardItem> items() {
        if (hasNoProvider()) {
            return List.of(InfoItem.of("Provider", "None: flags evaluate to their default values"));
        }
        List<CardItem> items = new ArrayList<>();
        FeatureProvider provider = api.getProvider();
        Metadata metadata = provider.getMetadata();
        items.add(InfoItem.code("Provider", metadata != null ? metadata.getName() : provider.getClass().getSimpleName()));
        items.add(InfoItem.of("State", describe(state())));
        if (provider instanceof CompositeFeatureProvider composite) {
            List<String> providers = new ArrayList<>();
            composite.getProviderStates().forEach((name, providerState) -> providers.add(name + ": " + describe(providerState)));
            items.add(InfoItem.of("Chained providers", providers));
        }
        return items;
    }

    private ProviderState state() {
        return api.getClient().getProviderState();
    }

    private boolean hasNoProvider() {
        return api.getProvider() instanceof NoOpProvider;
    }

    private static String describe(ProviderState state) {
        return switch (state) {
            case READY -> "Ready";
            case STALE -> "Stale: serving the last flags received";
            case NOT_READY -> "Not ready";
            case ERROR -> "Error";
            case FATAL -> "Fatal error";
        };
    }

}
