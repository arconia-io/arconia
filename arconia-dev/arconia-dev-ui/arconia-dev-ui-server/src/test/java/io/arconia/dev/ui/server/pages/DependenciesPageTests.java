package io.arconia.dev.ui.server.pages;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DefaultResourceLoader;

import io.arconia.dev.ui.api.DevUiSection;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link DependenciesPage}.
 */
class DependenciesPageTests {

    private final TablePage page = DependenciesPage.create(new ClassPathResource("sbom/META-INF/sbom/application.cdx.json"));

    @Test
    void pageListsTheDependenciesByNameWithTheLicenseToFilterBy() {
        assertThat(page.getId()).isEqualTo("dependencies");
        assertThat(page.getColumns()).containsExactly("Dependency", "Version", "Group", "License");
        assertThat(page.getFilterColumn()).isEqualTo("License");
        assertThat(page.getSection()).isNull();
        assertThat(page.getRows().get()).extracting(row -> texts(row).getFirst())
                .containsExactly("Catalog-Client", "logback-classic", "orders-client", "orders-client", "spring-core");
    }

    @Test
    void dependencyIsShownWithItsVersionGroupAndLicense() {
        TableRow row = row("spring-core");

        assertThat(texts(row)).containsExactly("spring-core", "7.0.11", "org.springframework", "Apache-2.0");
        assertThat(row.getDescription()).isEqualTo("Spring Core");
        assertThat(row.getDetails()).containsExactly(
                InfoItem.code("Required by", List.of("bookshop", "Catalog-Client")),
                InfoItem.code("Package URL", "pkg:maven/org.springframework/spring-core@7.0.11?type=jar"),
                InfoItem.of("Publisher", "Spring IO"), InfoItem.of("Type", "library"), InfoItem.of("Scope", "required"),
                InfoItem.code("Website", "https://github.com/spring-projects/spring-framework"));
    }

    /**
     * The SBOM tells what each dependency depends on. The page tells it the other way round:
     * what brings a dependency in, which is the application itself or another dependency.
     */
    @Test
    void dependencyTellsWhatRequiresIt() {
        assertThat(detail(row("logback-classic"), "Required by")).containsExactly("Catalog-Client");
        assertThat(detail(row("Catalog-Client"), "Required by")).containsExactly("bookshop");
        assertThat(row("orders-client").getDetails()).extracting(InfoItem::getLabel).doesNotContain("Required by");
    }

    /**
     * The Configuration section comes after the pages without a section, and this page is
     * meant to come after that section.
     */
    @Test
    void pageComesAfterTheConfigurationSection() {
        assertThat(page.getOrder()).isGreaterThan(DevUiSection.CONFIGURATION.getOrder());
    }

    /**
     * A license is given by its identifier, by its name, or as an expression.
     */
    @Test
    void licenseIsShownHoweverTheSbomGivesIt() {
        assertThat(texts(row("logback-classic")).getLast()).isEqualTo("EPL-1.0, GNU Lesser General Public License");
        assertThat(texts(row("Catalog-Client")).getLast()).isEqualTo("MIT OR Apache-2.0");
        assertThat(texts(row("orders-client")).getLast()).isEqualTo(DependenciesPage.NO_LICENSE);
    }

    /**
     * The rows of a page need different identifiers.
     */
    @Test
    void dependenciesWithTheSameCoordinatesAreBothListed() {
        assertThat(page.getRows().get()).extracting(TableRow::getId)
                .contains("com.acme:orders-client:1.0.0", "com.acme:orders-client:1.0.0 (2)").doesNotHaveDuplicates();
    }

    @Test
    void sbomIsFoundWhereSpringBootLooksForIt() {
        ClassLoader withSbom = new URLClassLoader(new URL[] { getClass().getResource("/sbom/") }, null);

        assertThat(DependenciesPage.findSbom(new DefaultResourceLoader(withSbom))).isNotNull();
        assertThat(DependenciesPage.findSbom(new DefaultResourceLoader(new URLClassLoader(new URL[0], null)))).isNull();
    }

    @Test
    void sbomThatCannotBeReadFailsThePage() {
        TablePage broken = DependenciesPage.create(new ByteArrayResource("not json".getBytes()));

        assertThatThrownBy(() -> broken.getRows().get()).isInstanceOf(RuntimeException.class);
    }

    private TableRow row(String name) {
        return page.getRows().get().stream().filter(row -> texts(row).getFirst().equals(name)).findFirst().orElseThrow();
    }

    private static List<String> detail(TableRow row, String label) {
        return row.getDetails().stream().filter(item -> item.getLabel().equals(label)).findFirst().orElseThrow().getValues();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(TableCell::text).toList();
    }

}
