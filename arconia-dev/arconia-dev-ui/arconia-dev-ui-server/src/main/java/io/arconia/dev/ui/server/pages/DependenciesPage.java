package io.arconia.dev.ui.server.pages;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.util.function.SingletonSupplier;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import io.arconia.core.annotations.Internal;
import io.arconia.dev.ui.api.DevUiSection;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The Dev UI page that lists the dependencies of the application, with their versions and
 * licenses, as its software bill of materials (SBOM) describes them.
 * <p>
 * The SBOM is the CycloneDX file that the build of the application generates and puts on the
 * class path, which Spring Boot sets up when the build applies the CycloneDX plugin. It is
 * the same file the {@code sbom} endpoint of Spring Boot Actuator serves. An application
 * without one has no such page.
 */
@Internal
public final class DependenciesPage {

    /**
     * Where Spring Boot looks for the SBOM of the application on the class path, in order.
     */
    public static final List<String> LOCATIONS = List.of("classpath:META-INF/sbom/application.cdx.json", "classpath:META-INF/sbom/bom.json");

    static final String NO_LICENSE = "Not declared";

    private static final JsonMapper jsonMapper = JsonMapper.builder().build();

    private DependenciesPage() {}

    /**
     * Returns the SBOM of the application, or {@code null} when it has none.
     */
    public static @Nullable Resource findSbom(ResourceLoader resourceLoader) {
        Assert.notNull(resourceLoader, "resourceLoader cannot be null");
        return LOCATIONS.stream().map(resourceLoader::getResource).filter(Resource::exists).findFirst().orElse(null);
    }

    /**
     * Creates the page for the given SBOM. The file is read the first time the page is shown,
     * and once, because it doesn't change while the application runs.
     */
    public static TablePage create(Resource sbom) {
        Assert.notNull(sbom, "sbom cannot be null");
        SingletonSupplier<List<TableRow>> rows = SingletonSupplier.of(() -> rows(sbom));
        return TablePage.builder()
                .id("dependencies")
                .title("Dependencies")
                .icon("package-search")
                // After the Configuration section, which comes after the other pages.
                .order(DevUiSection.CONFIGURATION.getOrder() + 100)
                .columns("Dependency", "Version", "Group", "License")
                .filterColumn("License")
                .rows(rows::obtain)
                .build();
    }

    private static List<TableRow> rows(Resource sbom) {
        JsonNode bom;
        try (InputStream inputStream = sbom.getInputStream()) {
            bom = jsonMapper.readTree(inputStream);
        } catch (IOException ex) {
            throw new UncheckedIOException("Cannot read the SBOM of the application", ex);
        }
        Map<String, Set<String>> requiredBy = requiredBy(bom);
        List<Component> sorted = new ArrayList<>();
        bom.path("components").forEach(component -> sorted.add(new Component(component)));
        sorted.sort(Comparator.comparing(Component::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Component::group).thenComparing(Component::version));
        List<TableRow> rows = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Component component : sorted) {
            // Two components can have the same coordinates, and the rows of a page need
            // different identifiers.
            String id = component.id();
            for (int number = 2; !ids.add(id); number++) {
                id = component.id() + " (" + number + ")";
            }
            rows.add(TableRow.builder()
                    .id(id)
                    .cells(component.name(), component.version(), component.group(), component.license())
                    .description(component.text("description"))
                    .details(component.details(requiredBy.getOrDefault(component.text("bom-ref"), Set.of())))
                    .build());
        }
        return List.copyOf(rows);
    }

    /**
     * For each component, by its reference, the names of what requires it: other components,
     * or the application itself, which is the component the SBOM is about. The SBOM lists
     * what each component depends on, and this is the same information the other way round.
     */
    private static Map<String, Set<String>> requiredBy(JsonNode bom) {
        Map<String, String> names = new HashMap<>();
        JsonNode application = bom.path("metadata").path("component");
        names.put(application.path("bom-ref").asString(""), application.path("name").asString(""));
        bom.path("components").forEach(component -> names.put(component.path("bom-ref").asString(""), component.path("name").asString("")));
        Map<String, Set<String>> requiredBy = new HashMap<>();
        bom.path("dependencies").forEach(dependency -> {
            String name = names.get(dependency.path("ref").asString(""));
            if (StringUtils.hasText(name)) {
                dependency.path("dependsOn").forEach(required -> requiredBy
                        .computeIfAbsent(required.asString(""), reference -> new TreeSet<>(String.CASE_INSENSITIVE_ORDER)).add(name));
            }
        });
        return requiredBy;
    }

    /**
     * A component of the SBOM. Every field of a component is optional except its name.
     */
    private record Component(JsonNode json) {

        String name() {
            return text("name");
        }

        String version() {
            return text("version");
        }

        String group() {
            return text("group");
        }

        String id() {
            String reference = text("bom-ref");
            return StringUtils.hasText(reference) ? reference : group() + ":" + name() + ":" + version();
        }

        /**
         * The licenses of the component: each one by its SPDX identifier, or by its name when
         * it has no identifier, or as a license expression.
         */
        String license() {
            List<String> licenses = new ArrayList<>();
            json.path("licenses").forEach(entry -> {
                JsonNode license = entry.path("license");
                String text = firstText(license.path("id"), license.path("name"), entry.path("expression"));
                if (StringUtils.hasText(text)) {
                    licenses.add(text);
                }
            });
            return licenses.isEmpty() ? NO_LICENSE : String.join(", ", licenses);
        }

        List<InfoItem> details(Set<String> requiredBy) {
            List<InfoItem> details = new ArrayList<>();
            if (!requiredBy.isEmpty()) {
                details.add(InfoItem.code("Required by", List.copyOf(requiredBy)));
            }
            addCode(details, "Package URL", text("purl"));
            add(details, "Publisher", text("publisher"));
            add(details, "Type", text("type"));
            add(details, "Scope", text("scope"));
            json.path("externalReferences").forEach(reference -> {
                if ("website".equals(reference.path("type").asString(""))) {
                    addCode(details, "Website", reference.path("url").asString(""));
                }
            });
            return details;
        }

        String text(String field) {
            return json.path(field).asString("");
        }

        private static String firstText(JsonNode... nodes) {
            for (JsonNode node : nodes) {
                if (StringUtils.hasText(node.asString(""))) {
                    return node.asString("");
                }
            }
            return "";
        }

        private static void add(List<InfoItem> details, String label, String value) {
            if (StringUtils.hasText(value)) {
                details.add(InfoItem.of(label, value));
            }
        }

        private static void addCode(List<InfoItem> details, String label, String value) {
            if (StringUtils.hasText(value)) {
                details.add(InfoItem.code(label, value));
            }
        }

    }

}
