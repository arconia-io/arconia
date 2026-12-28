package io.arconia.openfeature.provider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.Metadata;

import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Internal;

/**
 * Chooses the providers to use among the available ones. Providers are identified by the
 * name in their metadata.
 */
@Internal
public final class FeatureProviderSelector {

    private FeatureProviderSelector() {}

    /**
     * Returns the providers to use, in the order they are selected. Without a selection, the
     * only available provider is used, if any.
     * @throws FeatureProviderSelectionException if several providers are available and none
     * is selected, if a selected provider is not available, or if two providers share a name
     */
    public static List<FeatureProvider> select(List<FeatureProvider> available, List<String> selected) {
        Assert.notNull(available, "available cannot be null");
        Assert.notNull(selected, "selected cannot be null");

        Map<String, FeatureProvider> providers = new LinkedHashMap<>();
        for (FeatureProvider provider : available) {
            String name = getName(provider);
            if (providers.putIfAbsent(name, provider) != null) {
                List<String> names = available.stream().map(FeatureProviderSelector::getName).toList();
                throw new FeatureProviderSelectionException("Several OpenFeature providers are named '%s'".formatted(name), names, selected);
            }
        }
        List<String> names = List.copyOf(providers.keySet());

        if (selected.isEmpty()) {
            if (providers.size() > 1) {
                throw new FeatureProviderSelectionException("Several OpenFeature providers are available and none is selected", names, selected);
            }
            return List.copyOf(providers.values());
        }

        List<FeatureProvider> result = new ArrayList<>();
        for (String name : new LinkedHashSet<>(selected)) {
            FeatureProvider provider = providers.get(name);
            if (provider == null) {
                throw new FeatureProviderSelectionException("The selected OpenFeature provider '%s' is not available".formatted(name), names, selected);
            }
            result.add(provider);
        }
        return List.copyOf(result);
    }

    /**
     * Returns the name a provider is identified by.
     * @throws IllegalStateException if the provider has no name
     */
    public static String getName(FeatureProvider provider) {
        Metadata metadata = provider.getMetadata();
        String name = metadata != null ? metadata.getName() : null;
        Assert.state(StringUtils.hasText(name), () -> "The OpenFeature provider %s has no name in its metadata".formatted(provider.getClass().getName()));
        return name;
    }

}
