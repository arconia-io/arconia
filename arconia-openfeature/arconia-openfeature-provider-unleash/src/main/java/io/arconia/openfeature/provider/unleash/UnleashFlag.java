package io.arconia.openfeature.provider.unleash;

import org.jspecify.annotations.Nullable;

import io.arconia.core.annotations.Internal;

/**
 * A feature flag as Unleash last sent it to the provider.
 *
 * @param name the name of the flag
 * @param project the project the flag belongs to
 * @param type the type of the flag in Unleash, such as {@code release} or
 * {@code kill-switch}, if any
 * @param enabled whether the flag is enabled in the environment of the API token. An
 * enabled flag is still only on for the users its strategies select
 */
@Internal
public record UnleashFlag(String name, String project, @Nullable String type, boolean enabled) {}
