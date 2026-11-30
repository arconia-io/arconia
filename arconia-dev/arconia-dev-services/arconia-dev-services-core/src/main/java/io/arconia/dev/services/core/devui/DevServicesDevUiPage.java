package io.arconia.dev.services.core.devui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Internal;
import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.ContainerInfo.ContainerPort;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.api.registration.DevServiceRegistration.Origin;
import io.arconia.dev.ui.api.Card;
import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.CardWidth;
import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.LinkItem;
import io.arconia.dev.ui.api.LogItem;
import io.arconia.dev.ui.api.MappingItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.StatusLevel;
import io.arconia.dev.ui.api.Tag;

/**
 * The page of the Dev UI that shows the dev services of the application,
 * with one card for each of them.
 */
@Internal
public final class DevServicesDevUiPage {

    private static final int SHORT_ID_LENGTH = 12;

    private static final Tag DISCOVERED = new Tag("Discovered", "Another application started this container. This one only connects to it.");

    private static final Tag SHARED = new Tag("Shared", "This application started this container, and other applications can connect to it.");

    private static final Logger logger = LoggerFactory.getLogger(DevServicesDevUiPage.class);

    private DevServicesDevUiPage() {}

    /**
     * Creates the page for the given dev services. When several of them
     * have the same name, the first one is shown, as the Actuator endpoint does.
     */
    public static CardsPage create(Collection<DevServiceRegistration> registrations) {
        Map<String, DevServiceRegistration> registrationsByName = new LinkedHashMap<>();
        registrations.forEach(registration -> registrationsByName.putIfAbsent(registration.getName(), registration));
        return CardsPage.builder()
                .id("dev-services")
                .title("Dev Services")
                .icon("concierge-bell")
                .cardWidth(CardWidth.WIDE)
                .cards(() -> registrationsByName.values().stream().map(DevServicesDevUiPage::card).toList())
                .build();
    }

    private static Card card(DevServiceRegistration registration) {
        List<CardItem> items = new ArrayList<>();
        ContainerInfo containerInfo = containerInfo(registration);
        if (containerInfo != null) {
            items.add(InfoItem.builder()
                    .label("Container")
                    .values(containerIdentity(containerInfo))
                    .icon("container")
                    .code(true)
                    .build());
            items.add(InfoItem.builder()
                    .label("Image")
                    .value(containerInfo.getImageName())
                    .icon("layers")
                    .code(true)
                    .build());
            Map<Integer, Integer> ports = publishedPorts(containerInfo);
            if (!ports.isEmpty()) {
                MappingItem.Builder mappings = MappingItem.builder()
                        .label("Ports")
                        .icon("network")
                        .description("The ports of the container, each with the port of this machine it is published to.");
                ports.forEach((containerPort, localPort) -> mappings.mapping(String.valueOf(containerPort), String.valueOf(localPort)));
                items.add(mappings.build());
            }
        }

        for (DevServiceLink link : registration.getLinks()) {
            items.add(LinkItem.of(link.label(), link.url()));
        }

        if (containerInfo != null) {
            String containerId = containerInfo.getId();
            items.add(LogItem.of("Container logs", lines -> ContainerLogs.follow(containerId, lines)));
        }

        return Card.builder()
                .id(registration.getName())
                .title(registration.getTitle())
                .description(registration.getDescription())
                .icon(registration.getIcon())
                .documentation(registration.getDocumentation())
                .propertiesPrefix(registration.getPropertiesPrefix())
                .status(status(containerInfo))
                .tags(tags(registration, containerInfo))
                .items(items)
                .build();
    }

    /**
     * What sets a dev service apart from the usual one, whose container this application
     * started for itself alone: a container that another application started, or one that
     * this application started and that other applications can find and connect to.
     */
    private static List<Tag> tags(DevServiceRegistration registration, @Nullable ContainerInfo containerInfo) {
        if (registration.getOrigin() == Origin.DISCOVERED) {
            return List.of(DISCOVERED);
        }
        boolean discoverable = containerInfo != null
                && Boolean.parseBoolean(containerInfo.getLabels().get(DevServiceLabels.DISCOVERABLE));
        return discoverable ? List.of(SHARED) : List.of();
    }

    /**
     * The state of the container as the container runtime reports it. A running container is
     * what a dev service is expected to be, a container that has stopped is not, and any other
     * state is one that the container is passing through or was put in on purpose.
     */
    private static Status status(@Nullable ContainerInfo containerInfo) {
        if (containerInfo == null) {
            return Status.neutral("Not available");
        }
        String state = containerInfo.getState();
        StatusLevel level = switch (state.toLowerCase(Locale.ROOT)) {
            case "running" -> StatusLevel.SUCCESS;
            case "exited", "dead" -> StatusLevel.ERROR;
            default -> StatusLevel.WARNING;
        };
        return new Status(StringUtils.capitalize(state), level);
    }

    /**
     * The information about the container is read when the page is shown. It is not available
     * when the container is gone, for example after it has been removed manually.
     */
    private static @Nullable ContainerInfo containerInfo(DevServiceRegistration registration) {
        try {
            return registration.getContainerInfo().get();
        } catch (RuntimeException ex) {
            logger.debug("Dev Service '{}': failed to resolve container information", registration.getName(), ex);
            return null;
        }
    }

    /**
     * What to call the container when asking the container runtime about it: its names, which
     * the runtime reports with a slash before them, and the short form of its identifier.
     */
    private static List<String> containerIdentity(ContainerInfo containerInfo) {
        List<String> identity = new ArrayList<>();
        for (String name : containerInfo.getNames()) {
            identity.add(name.startsWith("/") ? name.substring(1) : name);
        }
        String id = containerInfo.getId();
        identity.add((id.length() > SHORT_ID_LENGTH) ? id.substring(0, SHORT_ID_LENGTH) : id);
        return identity;
    }

    /**
     * The ports of the container that are published on the host, each one with the host port,
     * in the order of the container ports. A port published on several host addresses is
     * listed once.
     */
    private static Map<Integer, Integer> publishedPorts(ContainerInfo containerInfo) {
        Map<Integer, Integer> ports = new TreeMap<>();
        for (ContainerPort port : containerInfo.getPorts()) {
            if (port.privatePort() != null && port.publicPort() != null) {
                ports.putIfAbsent(port.privatePort(), port.publicPort());
            }
        }
        return ports;
    }

}
