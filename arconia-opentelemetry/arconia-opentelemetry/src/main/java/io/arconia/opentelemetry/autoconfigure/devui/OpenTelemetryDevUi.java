package io.arconia.opentelemetry.autoconfigure.devui;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Function;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.sdk.common.export.RetryPolicy;
import io.opentelemetry.sdk.logs.SdkLoggerProvider;
import io.opentelemetry.sdk.logs.export.LogRecordExporter;
import io.opentelemetry.sdk.metrics.SdkMeterProvider;
import io.opentelemetry.sdk.metrics.export.MetricExporter;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.SpanExporter;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.type.MethodMetadata;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.opentelemetry.autoconfigure.OpenTelemetryProperties;
import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterProperties;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.EffectiveOtlpExporterConfig;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpExporterConfig;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.OpenTelemetryLoggingExporterProperties;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.otlp.OtlpLoggingConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.OpenTelemetryMetricsExporterProperties;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.otlp.OtlpMetricsConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.traces.OpenTelemetryTracingProperties;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.OpenTelemetryTracingExporterProperties;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;

/**
 * What the Dev UI shows about OpenTelemetry in the application: whether it is on, where each
 * signal (traces, metrics, logs) is exported to, and the resource that describes the
 * application in its telemetry.
 */
final class OpenTelemetryDevUi {

    static final String OFF = "Off";

    static final String NO_EXPORTER = "No exporter";

    private static final String CONSOLE = "Console";

    private static final AttributeKey<String> SERVICE_NAME = AttributeKey.stringKey("service.name");

    private static final String AUTO_CONFIGURATION_PACKAGE = OpenTelemetryProperties.class.getPackageName() + ".";

    private final ConfigurableListableBeanFactory beanFactory;

    OpenTelemetryDevUi(ConfigurableListableBeanFactory beanFactory) {
        this.beanFactory = beanFactory;
    }

    Status status() {
        return isEnabled() ? Status.success("Enabled") : Status.neutral("Disabled");
    }

    /**
     * The service name, where each signal goes, and how traces are sampled. A disabled
     * OpenTelemetry has nothing to show beyond its status.
     */
    List<CardItem> items() {
        if (!isEnabled()) {
            return List.of();
        }
        List<CardItem> items = new ArrayList<>();
        Resource resource = beanFactory.getBeanProvider(Resource.class).getIfAvailable();
        if (resource != null) {
            items.add(InfoItem.code("Service name", resource.getAttribute(SERVICE_NAME)));
        }
        for (Signal signal : signals()) {
            items.add(InfoItem.of(signal.name(), signal.summary()));
        }
        OpenTelemetryTracingProperties tracing = beanFactory.getBeanProvider(OpenTelemetryTracingProperties.class).getIfAvailable();
        if (tracing != null && hasBean(SdkTracerProvider.class)) {
            items.add(InfoItem.of("Sampling", readable(tracing.getSampling().getStrategy())));
        }
        return items;
    }

    /**
     * The attributes of the resource, sorted by name. The command line of the process can
     * hold secrets passed as arguments, so its attributes are hidden until asked for.
     */
    TablePage resourcePage() {
        return TablePage.builder()
                .id("resource")
                .title("Resource")
                .icon("tag")
                .columns("Attribute", "Value")
                .rows(() -> resourceAttributes().entrySet().stream()
                        .map(attribute -> TableRow.builder()
                                .id(attribute.getKey())
                                .cells(List.of(TableCell.text(attribute.getKey()),
                                        attribute.getKey().contains("command") ? TableCell.secret(attribute.getValue())
                                                : TableCell.text(attribute.getValue())))
                                .build())
                        .toList())
                .build();
    }

    int resourceCount() {
        return resourceAttributes().size();
    }

    /**
     * One row for each exporter of each signal, and one row for a signal that is off or has
     * no exporter, so that every signal is accounted for.
     */
    TablePage exportersPage() {
        return TablePage.builder()
                .id("exporters")
                .title("Exporters")
                .icon("send")
                .columns("Signal", "Exporter", "Endpoint")
                .rows(() -> {
                    List<TableRow> rows = new ArrayList<>();
                    for (Signal signal : signals()) {
                        if (signal.exporters().isEmpty()) {
                            rows.add(TableRow.builder().id(signal.name()).cells(signal.name(), signal.enabled() ? NO_EXPORTER : OFF, "").build());
                        }
                        for (Exporter exporter : signal.exporters()) {
                            rows.add(TableRow.builder()
                                    .id(signal.name() + "/" + exporter.beanName())
                                    .cells(List.of(TableCell.text(signal.name()), TableCell.text(exporter.kind()), TableCell.code(exporter.endpoint())))
                                    .details(exporter.details())
                                    .build());
                        }
                    }
                    return rows;
                })
                .build();
    }

    int exporterCount() {
        return signals().stream().mapToInt(signal -> signal.exporters().size()).sum();
    }

    private boolean isEnabled() {
        OpenTelemetryProperties properties = beanFactory.getBeanProvider(OpenTelemetryProperties.class).getIfAvailable();
        return properties != null && properties.isEnabled();
    }

    private Map<String, String> resourceAttributes() {
        Map<String, String> attributes = new TreeMap<>();
        Resource resource = beanFactory.getBeanProvider(Resource.class).getIfAvailable();
        if (resource != null) {
            resource.getAttributes().forEach((key, value) -> attributes.put(key.getKey(),
                    (value instanceof List<?> values) ? StringUtils.collectionToDelimitedString(values, ", ") : String.valueOf(value)));
        }
        return attributes;
    }

    private List<Signal> signals() {
        return List.of(
                signal("Traces", SdkTracerProvider.class, SpanExporter.class, OpenTelemetryTracingExporterProperties.class,
                        OpenTelemetryTracingExporterProperties::getOtlp, OtlpTracingConnectionDetails.class, OtlpTracingConnectionDetails::getTracesUrl),
                signal("Metrics", SdkMeterProvider.class, MetricExporter.class, OpenTelemetryMetricsExporterProperties.class,
                        OpenTelemetryMetricsExporterProperties::getOtlp, OtlpMetricsConnectionDetails.class, OtlpMetricsConnectionDetails::getMetricsUrl),
                signal("Logs", SdkLoggerProvider.class, LogRecordExporter.class, OpenTelemetryLoggingExporterProperties.class,
                        OpenTelemetryLoggingExporterProperties::getOtlp, OtlpLoggingConnectionDetails.class, OtlpLoggingConnectionDetails::getLogsUrl));
    }

    /**
     * A signal is on when the application has its provider, and its exporters are the
     * exporter beans of its kind. The three signals are set up the same way, each with its
     * own types.
     */
    private <P, D extends OtlpConnectionDetails> Signal signal(String name, Class<?> providerType, Class<?> exporterType, Class<P> propertiesType,
            Function<P, OtlpExporterConfig> otlp, Class<D> connectionDetailsType, BiFunction<D, Protocol, String> url) {
        boolean enabled = hasBean(providerType);
        List<Exporter> exporters = new ArrayList<>();
        if (enabled) {
            new TreeMap<>(beanFactory.getBeansOfType(exporterType, false, false)).forEach((beanName, exporter) -> exporters
                    .add(exporter(beanName, ClassUtils.getUserClass(exporter), propertiesType, otlp, connectionDetailsType, url)));
        }
        return new Signal(name, enabled, List.copyOf(exporters));
    }

    /**
     * What an exporter is, told by its class: the OTLP exporters of OpenTelemetry are named
     * after their protocol, and the ones that write to the console are the logging and
     * system out exporters. The classes are not referred to directly, because their
     * libraries are optional. Any other exporter is one the application defines, shown by
     * the name of its class.
     * <p>
     * The endpoint and the settings come from the configuration properties, so they are
     * only shown for the OTLP exporters that Arconia configures from them. An OTLP exporter
     * the application defines has its own, which can't be read from it.
     */
    private <P, D extends OtlpConnectionDetails> Exporter exporter(String beanName, Class<?> type, Class<P> propertiesType,
            Function<P, OtlpExporterConfig> otlp, Class<D> connectionDetailsType, BiFunction<D, Protocol, String> url) {
        String typeName = type.getSimpleName();
        Protocol protocol = typeName.startsWith("OtlpHttp") ? Protocol.HTTP_PROTOBUF : typeName.startsWith("OtlpGrpc") ? Protocol.GRPC : null;
        if (protocol == null) {
            return new Exporter(beanName, (typeName.startsWith("Logging") || typeName.startsWith("SystemOut")) ? CONSOLE : typeName, null,
                    List.of(InfoItem.code("Class", type.getName())));
        }
        List<InfoItem> details = new ArrayList<>();
        details.add(InfoItem.of("Protocol", readable(protocol)));
        P properties = beanFactory.getBeanProvider(propertiesType).getIfAvailable();
        OpenTelemetryExporterProperties commonProperties = beanFactory.getBeanProvider(OpenTelemetryExporterProperties.class).getIfAvailable();
        D connectionDetails = beanFactory.getBeanProvider(connectionDetailsType).getIfAvailable();
        String endpoint = null;
        if (isAutoConfigured(beanName) && properties != null && commonProperties != null && connectionDetails != null) {
            EffectiveOtlpExporterConfig config = new EffectiveOtlpExporterConfig(commonProperties, otlp.apply(properties));
            endpoint = EffectiveOtlpExporterConfig.toLoggableUrl(url.apply(connectionDetails, protocol));
            details.add(InfoItem.of("Compression", config.getCompression()));
            details.add(InfoItem.of("Timeout", readable(config.getTimeout())));
            details.add(InfoItem.of("Connect timeout", readable(config.getConnectTimeout())));
            RetryPolicy retryPolicy = config.getRetryPolicy();
            details.add(InfoItem.of("Maximum attempts", String.valueOf(retryPolicy != null ? retryPolicy.getMaxAttempts() : 1)));
            // The values of the headers often hold credentials, so only their names are shown.
            List<String> headers = List.copyOf(config.getHeaders(connectionDetails).keySet());
            if (!headers.isEmpty()) {
                details.add(InfoItem.code("Headers", headers));
            }
            if (StringUtils.hasText(config.getSslBundleName())) {
                details.add(InfoItem.code("SSL bundle", config.getSslBundleName()));
            }
        }
        details.add(InfoItem.code("Class", type.getName()));
        return new Exporter(beanName, "OTLP (%s)".formatted(readable(protocol)), endpoint, details);
    }

    /**
     * Whether Arconia configures the bean, rather than the application defining it.
     */
    private boolean isAutoConfigured(String beanName) {
        if (!beanFactory.containsBeanDefinition(beanName)
                || !(beanFactory.getBeanDefinition(beanName) instanceof AnnotatedBeanDefinition beanDefinition)) {
            return false;
        }
        MethodMetadata factoryMethod = beanDefinition.getFactoryMethodMetadata();
        return factoryMethod != null && factoryMethod.getDeclaringClassName().startsWith(AUTO_CONFIGURATION_PACKAGE);
    }

    private static String readable(Protocol protocol) {
        return switch (protocol) {
            case HTTP_PROTOBUF -> "HTTP/Protobuf";
            case GRPC -> "gRPC";
        };
    }

    /**
     * A duration in seconds when it is a whole number of them, as it is usually configured,
     * and in milliseconds otherwise.
     */
    private static String readable(Duration duration) {
        return (duration.toMillis() % 1000 == 0) ? duration.toSeconds() + "s" : duration.toMillis() + "ms";
    }

    /**
     * The name of a constant as words, such as "Parent based always on".
     */
    private static String readable(Enum<?> constant) {
        return StringUtils.capitalize(constant.name().toLowerCase(Locale.ROOT).replace('_', ' '));
    }

    private boolean hasBean(Class<?> type) {
        return beanFactory.getBeanNamesForType(type, false, false).length > 0;
    }

    /**
     * A signal of OpenTelemetry in the application, with the exporters that send it.
     */
    private record Signal(String name, boolean enabled, List<Exporter> exporters) {

        /**
         * What the card says about the signal: that it is off, that nothing exports it, or
         * each exporter with the host and port it sends to. The Exporters page has the whole
         * endpoint, which is too long for a card.
         */
        List<String> summary() {
            if (!enabled) {
                return List.of(OFF);
            }
            if (exporters.isEmpty()) {
                return List.of(NO_EXPORTER);
            }
            List<String> summary = new ArrayList<>();
            for (Exporter exporter : exporters) {
                summary.add(exporter.kind());
                if (exporter.endpoint() != null) {
                    summary.add(hostAndPort(exporter.endpoint()));
                }
            }
            return summary;
        }

    }

    private static String hostAndPort(String endpoint) {
        try {
            String authority = URI.create(endpoint).getAuthority();
            return (authority != null) ? authority : endpoint;
        } catch (IllegalArgumentException ex) {
            return endpoint;
        }
    }

    /**
     * An exporter of a signal: what it is, where it sends to when that is known, and its
     * settings.
     */
    private record Exporter(String beanName, String kind, @Nullable String endpoint, List<InfoItem> details) {
    }

}
