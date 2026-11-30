package io.arconia.opentelemetry.testcontainers;

/**
 * Images used in tests.
 */
public final class Images {

    public static final String CLICKHOUSE = "clickhouse/clickhouse-server:26.11-distroless";

    public static final String FLOCI = "floci/floci:2.6.0";

    public static final String LANGFUSE = "langfuse/langfuse:4.90";

    public static final String LANGFUSE_WORKER = "langfuse/langfuse-worker:4.90";

    public static final String LGTM = "grafana/otel-lgtm:0.41.2";

    public static final String OTEL_COLLECTOR = "otel/opentelemetry-collector-contrib:0.166.0";

    public static final String OPENLIT = "ghcr.io/openlit/openlit:2.2.0";

    public static final String POSTGRES = "postgres:19.0-alpine";

    public static final String PHOENIX = "arizephoenix/phoenix:version-22.1-nonroot";

    public static final String REDIS = "redis:8.12-alpine";

    private Images() {
    }

}
