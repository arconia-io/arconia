package io.arconia.opentelemetry.autoconfigure.devui;

import java.util.List;

import io.opentelemetry.exporter.otlp.trace.OtlpGrpcSpanExporter;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.opentelemetry.autoconfigure.OpenTelemetryAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.logs.OpenTelemetryLoggingAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.OpenTelemetryLoggingExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.OpenTelemetryMetricsAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.OpenTelemetryMetricsExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.resource.OpenTelemetryResourceAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.traces.OpenTelemetryTracingAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.OpenTelemetryTracingExporterAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryDevUiAutoConfiguration}.
 */
class OpenTelemetryDevUiAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenTelemetryAutoConfiguration.class, OpenTelemetryResourceAutoConfiguration.class,
                    OpenTelemetryExporterAutoConfiguration.class, OpenTelemetryTracingAutoConfiguration.class,
                    OpenTelemetryTracingExporterAutoConfiguration.class, OpenTelemetryMetricsAutoConfiguration.class,
                    OpenTelemetryMetricsExporterAutoConfiguration.class, OpenTelemetryLoggingAutoConfiguration.class,
                    OpenTelemetryLoggingExporterAutoConfiguration.class, OpenTelemetryDevUiAutoConfiguration.class))
            .withPropertyValues("spring.application.name=bookshop");

    @Test
    void moduleIsContributedToAnApplicationWithTheDevUi() {
        contextRunner.run(context -> {
            DevUiModule module = context.getBean(DevUiModule.class);
            assertThat(module.getId()).isEqualTo("opentelemetry");
            assertThat(module.getTitle()).isEqualTo("OpenTelemetry");
            assertThat(module.getPropertiesPrefix()).isEqualTo("arconia.otel");
            assertThat(module.getLibraries()).extracting(Library::name)
                    .containsExactly("OpenTelemetry SDK", "Micrometer", "Micrometer Tracing");
            assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("resource", "exporters");
            assertThat(module.getStatus().get()).isEqualTo(Status.success("Enabled"));
        });
    }

    @Test
    void moduleIsNotContributedWithoutTheDevUi() {
        contextRunner
                .withClassLoader(new FilteredClassLoader(DevUiModule.class))
                .run(context -> assertThat(context).doesNotHaveBean(OpenTelemetryDevUiAutoConfiguration.class));
    }

    @Test
    void cardTellsWhereEachSignalIsExportedTo() {
        contextRunner.run(context -> {
            List<CardItem> items = context.getBean(DevUiModule.class).getItems().get();

            assertThat(items).extracting(CardItem::getLabel).containsExactly("Service name", "Traces", "Metrics", "Logs", "Sampling");
            assertThat(items).contains(
                    InfoItem.code("Service name", "bookshop"),
                    InfoItem.of("Traces", List.of("OTLP (HTTP/Protobuf)", "localhost:4318")),
                    InfoItem.of("Metrics", List.of("OTLP (HTTP/Protobuf)", "localhost:4318")),
                    InfoItem.of("Logs", List.of("OTLP (HTTP/Protobuf)", "localhost:4318")),
                    InfoItem.of("Sampling", "Parent based always on"));
        });
    }

    @Test
    void cardFollowsTheProtocolAndTheEndpointOfEachSignal() {
        contextRunner
                .withPropertyValues("arconia.otel.exporter.otlp.endpoint=http://collector:4318",
                        "arconia.otel.traces.exporter.otlp.protocol=grpc",
                        "arconia.otel.traces.exporter.otlp.endpoint=http://user:secret@traces:4317")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).contains(
                        InfoItem.of("Traces", List.of("OTLP (gRPC)", "traces:4317")),
                        InfoItem.of("Metrics", List.of("OTLP (HTTP/Protobuf)", "collector:4318"))));
    }

    @Test
    void signalThatIsOffAndSignalWrittenToTheConsoleAreToldApart() {
        contextRunner
                .withPropertyValues("arconia.otel.traces.enabled=false", "arconia.otel.metrics.exporter.type=console",
                        "arconia.otel.logs.exporter.type=none")
                .run(context -> {
                    List<CardItem> items = context.getBean(DevUiModule.class).getItems().get();

                    assertThat(items).contains(InfoItem.of("Traces", OpenTelemetryDevUi.OFF), InfoItem.of("Metrics", "Console"),
                            InfoItem.of("Logs", OpenTelemetryDevUi.NO_EXPORTER));
                    assertThat(items).extracting(CardItem::getLabel).doesNotContain("Sampling");
                });
    }

    @Test
    void everySignalWrittenToTheConsoleIsShownAsConsole() {
        contextRunner
                .withPropertyValues("arconia.otel.exporter.type=console")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).contains(
                        InfoItem.of("Traces", "Console"), InfoItem.of("Metrics", "Console"), InfoItem.of("Logs", "Console")));
    }

    /**
     * A developer who sees no telemetry looks at the card for the reason.
     */
    @Test
    void cardOfADisabledOpenTelemetryOnlyTellsThatItIsDisabled() {
        contextRunner
                .withPropertyValues("arconia.otel.enabled=false")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);

                    assertThat(module.getStatus().get()).isEqualTo(Status.neutral("Disabled"));
                    assertThat(module.getItems().get()).isEmpty();
                    assertThat(rows(module, 1)).extracting(row -> texts(row).get(1)).containsOnly(OpenTelemetryDevUi.OFF);
                    assertThat(module.getPages().get(1).count().get()).isZero();
                });
    }

    @Test
    void resourcePageListsTheAttributesOfTheResource() {
        contextRunner.run(context -> {
            DevUiModule module = context.getBean(DevUiModule.class);
            List<TableRow> rows = rows(module, 0);

            assertThat(rows).extracting(TableRow::getId).isSorted().contains("service.name");
            assertThat(rows).filteredOn(row -> row.getId().equals("service.name")).singleElement()
                    .satisfies(row -> assertThat(texts(row)).containsExactly("service.name", "bookshop"));
            assertThat(module.getPages().get(0).count().get()).isEqualTo(rows.size());
        });
    }

    @Test
    void exportersPageTellsTheSettingsOfEachExporterWithoutTheValuesOfItsHeaders() {
        contextRunner
                .withPropertyValues("arconia.otel.exporter.otlp.headers.Authorization=Bearer s3cret",
                        "arconia.otel.logs.exporter.otlp.timeout=3s")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    List<TableRow> rows = rows(module, 1);

                    assertThat(rows).extracting(row -> texts(row)).containsExactly(
                            List.of("Traces", "OTLP (HTTP/Protobuf)", "http://localhost:4318/v1/traces"),
                            List.of("Metrics", "OTLP (HTTP/Protobuf)", "http://localhost:4318/v1/metrics"),
                            List.of("Logs", "OTLP (HTTP/Protobuf)", "http://localhost:4318/v1/logs"));
                    TableRow logs = rows.getLast();
                    assertThat(logs.getCells().getLast()).isInstanceOf(TableCell.Code.class);
                    assertThat(logs.getDetails()).contains(InfoItem.of("Protocol", "HTTP/Protobuf"), InfoItem.of("Compression", "gzip"),
                            InfoItem.of("Timeout", "3s"), InfoItem.code("Headers", List.of("Authorization")));
                    assertThat(rows).allSatisfy(row -> assertThat(row.getDetails().toString()).doesNotContain("s3cret"));
                    assertThat(module.getPages().get(1).count().get()).isEqualTo(3);
                });
    }

    /**
     * The properties say nothing about an exporter the application builds itself.
     */
    @Test
    void exporterDefinedByTheApplicationIsShownWithoutTheSettingsFromTheProperties() {
        contextRunner
                .withPropertyValues("arconia.otel.exporter.otlp.headers.Authorization=Bearer s3cret")
                .withBean(OtlpGrpcSpanExporter.class, () -> OtlpGrpcSpanExporter.builder().setEndpoint("http://tempo:4317").build())
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);

                    assertThat(module.getItems().get()).contains(InfoItem.of("Traces", "OTLP (gRPC)"),
                            InfoItem.of("Metrics", List.of("OTLP (HTTP/Protobuf)", "localhost:4318")));
                    TableRow traces = rows(module, 1).getFirst();
                    assertThat(texts(traces)).containsExactly("Traces", "OTLP (gRPC)", "");
                    assertThat(traces.getDetails()).containsExactly(InfoItem.of("Protocol", "gRPC"),
                            InfoItem.code("Class", OtlpGrpcSpanExporter.class.getName()));
                });
    }

    private static List<TableRow> rows(DevUiModule module, int page) {
        return ((TablePage) module.getPages().get(page).page()).getRows().get();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(TableCell::text).toList();
    }

}
