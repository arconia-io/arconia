package io.arconia.dev.ui.server.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootVersion;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link LibraryVersion}.
 */
class LibraryVersionTests {

    @Test
    void versionOfALibraryIsTheOneItsJarDeclares() {
        assertThat(LibraryVersion.of(SpringApplication.class))
                .isEqualTo(SpringBootVersion.getVersion());
    }

    @Test
    void classThatComesFromNoJarHasNoVersion() {
        assertThat(LibraryVersion.of(LibraryVersionTests.class)).isNull();
        assertThat(LibraryVersion.of(String.class)).isNull();
    }

    @ParameterizedTest
    @CsvSource({
            "/home/dev/.gradle/caches/caffeine-3.2.0.jar, 3.2.0",
            "/home/dev/.m2/repository/spring-data-jpa-4.0.0-SNAPSHOT.jar, 4.0.0-SNAPSHOT",
            "/app/lib/jakarta.persistence-api-3.2.0.jar/, 3.2.0",
            "nested:/app/shop.jar/!BOOT-INF/lib/hibernate-core-7.1.0.Final.jar!/, 7.1.0.Final",
            "/app/lib/log4j-over-slf4j-2.0.17.jar, 2.0.17" })
    void versionIsReadFromTheNameOfAJar(String path, String version) {
        assertThat(LibraryVersion.versionFromJarName(path)).isEqualTo(version);
    }

    @ParameterizedTest
    @CsvSource({
            "/app/lib/guava-33.0.0-jre.jar, 33.0.0-jre",
            "/app/lib/flyway-core-11.0.0-sources.jar, 11.0.0-sources",
            "/app/lib/log4j-1.2-api-2.20.0.jar, 1.2-api-2.20.0" })
    void versionReadFromTheNameOfAJarIsABestGuess(String path, String version) {
        assertThat(LibraryVersion.versionFromJarName(path)).isEqualTo(version);
    }

    @ParameterizedTest
    @CsvSource({ "7.5.2.RELEASE/5728917, 7.5.2.RELEASE", "4.1.3, 4.1.3", "' 7.4.15.Final ', 7.4.15.Final", "1.0 / abc, 1.0",
            "6.3.0-76f6a1e888163f7aa7c82e671bda1c284c66824b, 6.3.0",
            "' 6.3.0-76F6A1E888163F7AA7C82E671BDA1C284C66824B ', 6.3.0" })
    void versionIsShownWithoutTheBuildItComesFrom(String declared, String version) {
        assertThat(LibraryVersion.releaseVersion(declared)).isEqualTo(version);
    }

    /**
     * Only a full Git commit is dropped: a shorter run of hexadecimal characters after a dash
     * can be a genuine part of the version.
     */
    @ParameterizedTest
    @ValueSource(strings = { "1.0.0-20260923", "2.1.0-abc1234", "-76f6a1e888163f7aa7c82e671bda1c284c66824b",
            "1.0.0-76f6a1e888163f7aa7c82e671bda1c284c66824g", "1.0.0-76f6a1e888163f7aa7c82e671bda1c284c66824b0" })
    void versionWithoutAFullGitCommitIsKept(String declared) {
        assertThat(LibraryVersion.releaseVersion(declared)).isEqualTo(declared);
    }

    @ParameterizedTest
    @ValueSource(strings = { "/app/build/classes/java/main/", "/app/lib/tools.jar", "/app/lib/my-library.jar", "/app/shop-1.0.jar/BOOT-INF/classes/",
            "", "/app/lib/library-.jar" })
    void pathWithoutAVersionedJarHasNoVersion(String path) {
        assertThat(LibraryVersion.versionFromJarName(path)).isNull();
    }

}
