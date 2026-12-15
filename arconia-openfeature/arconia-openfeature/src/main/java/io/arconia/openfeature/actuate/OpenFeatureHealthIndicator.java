package io.arconia.openfeature.actuate;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.Metadata;
import dev.openfeature.sdk.OpenFeatureAPI;
import dev.openfeature.sdk.ProviderState;

import org.springframework.boot.health.contributor.AbstractHealthIndicator;
import org.springframework.boot.health.contributor.Health;
import org.springframework.util.Assert;

import io.arconia.openfeature.provider.CompositeFeatureProvider;

/**
 * Health indicator for the OpenFeature provider of the application.
 * <p>
 * The health is up while the provider serves flags, also when they are stale. It is down
 * when the provider reports an error, and unknown while the provider is not ready, which
 * includes an application without a provider. With chained providers, the details list the
 * state of each one.
 */
public final class OpenFeatureHealthIndicator extends AbstractHealthIndicator {

    private final OpenFeatureAPI api;

    private final Client client;

    public OpenFeatureHealthIndicator(OpenFeatureAPI api) {
        super("OpenFeature health check failed");
        Assert.notNull(api, "api cannot be null");
        this.api = api;
        // The health is about the default provider.
        this.client = api.getClient();
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        FeatureProvider provider = api.getProvider();
        Metadata metadata = provider.getMetadata();
        if (metadata != null) {
            builder.withDetail("provider", metadata.getName());
        }
        ProviderState state = client.getProviderState();
        builder.withDetail("state", state.name());
        if (provider instanceof CompositeFeatureProvider composite) {
            builder.withDetail("providers", composite.getProviderStates());
        }

        switch (state) {
            case READY, STALE -> builder.up();
            case NOT_READY -> builder.unknown();
            case ERROR, FATAL -> builder.down();
        }
    }

}
