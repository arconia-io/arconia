package io.arconia.openfeature.provider.unleash;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicBoolean;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the feature flags last received from Unleash in a file, so that an application
 * that starts while Unleash can't be reached has flags to serve.
 * <p>
 * The file holds the feature flags as Unleash returns them, which is also what the Unleash
 * SDKs keep in their own backup files. Neither reading nor writing ever throws: the backup
 * is a help, and the provider works without it.
 */
final class FlagsBackup {

    private static final Logger logger = LoggerFactory.getLogger(FlagsBackup.class);

    private final Path file;

    private final AtomicBoolean writeFailureReported = new AtomicBoolean();

    FlagsBackup(Path file) {
        this.file = file.toAbsolutePath();
    }

    Path getFile() {
        return file;
    }

    /**
     * Reads the feature flags from the file, if it's there and can be read.
     */
    @Nullable
    String read() {
        try {
            return Files.readString(file);
        } catch (NoSuchFileException ex) {
            logger.debug("There is no backup of the feature flags at {} yet", file);
            return null;
        } catch (IOException | RuntimeException ex) {
            logger.warn("The backup of the feature flags at {} could not be read: {}", file, ex.toString());
            return null;
        }
    }

    /**
     * Writes the feature flags to the file. They are written next to it first and moved into
     * place, so that the file never holds only part of them. A failure is logged as a warning
     * the first time only, since it would otherwise be logged each time the flags change.
     */
    void write(String features) {
        Path temporary = null;
        try {
            Path directory = file.getParent();
            if (directory != null) {
                Files.createDirectories(directory);
            }
            // A temporary file is only readable by its owner, where the file system knows about owners.
            temporary = Files.createTempFile(directory, file.getFileName().toString(), ".tmp");
            Files.writeString(temporary, features);
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
            logger.debug("Wrote the backup of the feature flags to {}", file);
        } catch (IOException | RuntimeException ex) {
            delete(temporary);
            if (writeFailureReported.compareAndSet(false, true)) {
                logger.warn("The backup of the feature flags could not be written to {}: {}. Further failures are logged at debug level", file, ex.toString());
            } else {
                logger.debug("The backup of the feature flags could not be written to {}: {}", file, ex.toString());
            }
        }
    }

    private static void delete(@Nullable Path temporary) {
        if (temporary != null) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException ex) {
                // Nothing more to do about a file that is only in the way.
            }
        }
    }

}
