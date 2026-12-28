package io.arconia.openfeature.provider.unleash;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link FlagsBackup}.
 */
class FlagsBackupTests {

    @TempDir
    Path directory;

    @Test
    void whenNoFileThenNothingIsRead() {
        assertThat(new FlagsBackup(directory.resolve("flags.json")).read()).isNull();
    }

    @Test
    void whenWrittenThenTheSameFlagsAreRead() {
        var backup = new FlagsBackup(directory.resolve("flags.json"));
        backup.write(UnleashStub.FEATURES);
        assertThat(backup.read()).isEqualTo(UnleashStub.FEATURES);
    }

    @Test
    void whenWrittenAgainThenTheFileHoldsTheLastFlagsAndNothingElseIsLeft() throws IOException {
        var backup = new FlagsBackup(directory.resolve("flags.json"));
        backup.write("first");
        backup.write("second");
        assertThat(backup.read()).isEqualTo("second");
        try (var files = Files.list(directory)) {
            assertThat(files).containsExactly(directory.resolve("flags.json"));
        }
    }

    @Test
    void whenDirectoryMissingThenItIsCreated() {
        var backup = new FlagsBackup(directory.resolve("unleash/backup/flags.json"));
        backup.write("flags");
        assertThat(backup.read()).isEqualTo("flags");
    }

    @Test
    void whenFileCannotBeWrittenThenNothingIsThrown() throws IOException {
        // A file where a directory is needed.
        Path blocker = Files.writeString(directory.resolve("blocker"), "");
        var backup = new FlagsBackup(blocker.resolve("flags.json"));
        backup.write("flags");
        backup.write("flags");
        assertThat(backup.read()).isNull();
    }

    @Test
    void whenFileCannotBeReadThenNothingIsRead() {
        // A directory where a file is needed.
        assertThat(new FlagsBackup(directory).read()).isNull();
    }

}
