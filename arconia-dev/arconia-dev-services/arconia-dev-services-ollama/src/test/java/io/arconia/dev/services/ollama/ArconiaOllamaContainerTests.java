package io.arconia.dev.services.ollama;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link ArconiaOllamaContainer}.
 */
class ArconiaOllamaContainerTests {

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "Windows 11, 5.15.167.4-microsoft-standard-WSL2, true",
            "Windows 11, null, true",
            "Linux, 5.15.167.4-microsoft-standard-WSL2, true",
            "Linux, 6.10.14-linuxkit, false",
            "Linux, 6.8.0-49-generic, false",
            "Linux, null, false",
            "Mac OS X, 6.10.14-linuxkit, false",
            "Darwin, 6.10.14-linuxkit, false" })
    void containerStartsWithoutGpuOnWindowsAndOnWsl2(String osName, String dockerKernelVersion, boolean withoutGpu) {
        assertThat(ArconiaOllamaContainer.startsWithoutGpu(osName, dockerKernelVersion)).isEqualTo(withoutGpu);
    }

}
