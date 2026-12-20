package io.arconia.observation.fixtures;

import io.opentelemetry.sdk.OpenTelemetrySdk;

/**
 * Breaks the rules on purpose: a semantic convention using the OpenTelemetry SDK.
 */
public class OpenTelemetrySdkConvention {

    OpenTelemetrySdk sdk = OpenTelemetrySdk.builder().build();

}
