package io.arconia.dev.services.core.devui;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.ContainerInfo.ContainerPort;
import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.api.registration.DevServiceRegistration.Origin;
import io.arconia.dev.ui.api.Card;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.StatusLevel;
import io.arconia.dev.ui.api.Tag;
import io.arconia.dev.ui.api.CardWidth;
import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.LinkItem;
import io.arconia.dev.ui.api.LogItem;
import io.arconia.dev.ui.api.MappingItem;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevServicesDevUiPage}.
 */
class DevServicesDevUiPageTests {

    @Test
    void pageIsIdentifiedAsDevServices() {
        CardsPage page = DevServicesDevUiPage.create(List.of());

        assertThat(page.getId()).isEqualTo("dev-services");
        assertThat(page.getTitle()).isEqualTo("Dev Services");
        assertThat(page.getIcon()).isEqualTo("concierge-bell");
        assertThat(page.getCardWidth()).isEqualTo(CardWidth.WIDE);
        assertThat(page.getCards().get()).isEmpty();
    }

    @Test
    void cardDescribesTheDevServiceAndItsContainer() {
        DevServiceRegistration registration = registration("lgtm", Origin.MANAGED)
                .title("Grafana LGTM")
                .description("Observability platform based on OpenTelemetry.")
                .documentation("https://docs.arconia.io/arconia/latest/dev-services/lgtm/")
                .propertiesPrefix("arconia.dev.services.lgtm")
                .icon("chart-spline")
                .containerInfo(() -> containerInfo("grafana/otel-lgtm", "Up 5 minutes", List.of(
                        new ContainerPort("0.0.0.0", 4318, 54318, "tcp"),
                        new ContainerPort("::", 4318, 54318, "tcp"),
                        new ContainerPort("0.0.0.0", 3000, 53000, "tcp"),
                        new ContainerPort(null, 9090, null, "tcp"))))
                .links(List.of(new DevServiceLink("Grafana", "http://localhost:53000")))
                .build();

        Card card = DevServicesDevUiPage.create(List.of(registration)).getCards().get().getFirst();

        assertThat(card.getId()).isEqualTo("lgtm");
        assertThat(card.getTitle()).isEqualTo("Grafana LGTM");
        assertThat(card.getDescription()).isEqualTo("Observability platform based on OpenTelemetry.");
        assertThat(card.getDocumentation()).isEqualTo("https://docs.arconia.io/arconia/latest/dev-services/lgtm/");
        assertThat(card.getPropertiesPrefix()).isEqualTo("arconia.dev.services.lgtm");
        assertThat(card.getIcon()).isEqualTo("chart-spline");
        assertThat(card.getStatus()).isEqualTo(Status.success("Running"));
        assertThat(card.getTags()).isEmpty();
        assertThat(card.getItems()).startsWith(
                InfoItem.builder().label("Container").values(List.of("tender_chaplygin", "62ff144e1f53")).icon("container").code(true).build(),
                InfoItem.builder().label("Image").value("grafana/otel-lgtm").icon("layers").code(true).build(),
                MappingItem.builder().label("Ports").mapping("3000", "53000").mapping("4318", "54318").icon("network")
                        .description("The ports of the container, each with the port of this machine it is published to.").build(),
                LinkItem.of("Grafana", "http://localhost:53000"));
        assertThat(card.getItems().getLast()).isInstanceOfSatisfying(LogItem.class,
                logs -> assertThat(logs.getLabel()).isEqualTo("Container logs"));
    }

    @ParameterizedTest
    @CsvSource({ "running, Running, SUCCESS", "exited, Exited, ERROR", "dead, Dead, ERROR", "created, Created, WARNING",
            "paused, Paused, WARNING", "restarting, Restarting, WARNING", "removing, Removing, WARNING" })
    void statusOfTheCardIsTheStateOfTheContainer(String state, String text, StatusLevel level) {
        DevServiceRegistration registration = registration("redis", Origin.MANAGED)
                .containerInfo(() -> ContainerInfo.builder().id("1234").imageName("redis").names(List.of("/redis"))
                        .ports(List.of()).labels(Map.of()).state(state).status("Up 5 minutes").build())
                .build();

        Card card = DevServicesDevUiPage.create(List.of(registration)).getCards().get().getFirst();

        assertThat(card.getStatus()).isEqualTo(new Status(text, level));
    }

    @Test
    void cardHasNoPortsWhenTheContainerPublishesNone() {
        DevServiceRegistration registration = registration("redis", Origin.MANAGED)
                .containerInfo(() -> containerInfo("redis", "Up 5 minutes", List.of(new ContainerPort(null, 6379, null, "tcp"))))
                .build();

        Card card = DevServicesDevUiPage.create(List.of(registration)).getCards().get().getFirst();

        assertThat(card.getItems()).extracting("label").containsExactly("Container", "Image", "Container logs");
    }

    @Test
    void cardTellsWhenTheContainerWasStartedByAnotherApplication() {
        DevServiceRegistration registration = registration("redis", Origin.DISCOVERED).build();

        Card card = DevServicesDevUiPage.create(List.of(registration)).getCards().get().getFirst();

        assertThat(card.getTags()).containsExactly(
                new Tag("Discovered", "Another application started this container. This one only connects to it."));
    }

    @Test
    void cardTellsWhenOtherApplicationsCanConnectToTheContainer() {
        DevServiceRegistration registration = registration("redis", Origin.MANAGED)
                .containerInfo(() -> ContainerInfo.builder().id("1234").imageName("redis").names(List.of("/redis")).ports(List.of())
                        .labels(Map.of("io.arconia.dev-service.discoverable", "true")).state("running").status("Up 5 minutes").build())
                .build();

        Card card = DevServicesDevUiPage.create(List.of(registration)).getCards().get().getFirst();

        assertThat(card.getTags()).containsExactly(
                new Tag("Shared", "This application started this container, and other applications can connect to it."));
    }

    @Test
    void cardIsShownWhenTheContainerInformationIsNotAvailable() {
        DevServiceRegistration registration = registration("redis", Origin.MANAGED)
                .containerInfo(() -> {
                    throw new IllegalStateException("container not found");
                })
                .links(List.of(new DevServiceLink("Console", "http://localhost:8001")))
                .build();

        Card card = DevServicesDevUiPage.create(List.of(registration)).getCards().get().getFirst();

        assertThat(card.getStatus()).isEqualTo(Status.neutral("Not available"));
        assertThat(card.getTags()).isEmpty();
        assertThat(card.getItems()).containsExactly(LinkItem.of("Console", "http://localhost:8001"));
    }

    @Test
    void containerInformationIsReadEachTimeThePageIsShown() {
        AtomicInteger calls = new AtomicInteger();
        Supplier<ContainerInfo> containerInfo = () -> {
            calls.incrementAndGet();
            return containerInfo("redis", "Up 5 minutes", List.of());
        };
        CardsPage page = DevServicesDevUiPage.create(List.of(registration("redis", Origin.MANAGED).containerInfo(containerInfo).build()));

        assertThat(calls).hasValue(0);
        page.getCards().get();
        page.getCards().get();
        assertThat(calls).hasValue(2);
    }

    @Test
    void whenSeveralDevServicesHaveTheSameNameThenTheFirstIsShown() {
        DevServiceRegistration first = registration("redis", Origin.MANAGED).title("First").build();
        DevServiceRegistration second = registration("redis", Origin.MANAGED).title("Second").build();

        List<Card> cards = DevServicesDevUiPage.create(List.of(first, second)).getCards().get();

        assertThat(cards).extracting(Card::getTitle).containsExactly("First");
    }

    private static DevServiceRegistration.Builder registration(String name, Origin origin) {
        return DevServiceRegistration.builder()
                .name(name)
                .title(name + " dev service")
                .origin(origin)
                .containerInfo(() -> containerInfo(name, "Up 5 minutes", List.of()));
    }

    private static ContainerInfo containerInfo(String imageName, String status, List<ContainerPort> ports) {
        return ContainerInfo.builder()
                .id("62ff144e1f53a7c9d0b1e2f3a4b5c6d7e8f9a0b1c2d3e4f5a6b7c8d9e0f1a2b3")
                .imageName(imageName)
                .names(List.of("/tender_chaplygin"))
                .ports(ports)
                .labels(Map.of())
                .state("running")
                .status(status)
                .build();
    }

}
