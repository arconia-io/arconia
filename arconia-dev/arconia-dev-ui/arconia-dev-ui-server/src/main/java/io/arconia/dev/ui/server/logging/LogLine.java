package io.arconia.dev.ui.server.logging;

import org.jspecify.annotations.Nullable;

import io.arconia.core.annotations.Internal;

/**
 * A log line of the application, as shown in the Dev UI console.
 *
 * @param time when the line was logged, in milliseconds since the epoch
 * @param level the level of the line (e.g. {@code INFO}), or {@code null} for a marker
 * @param logger the name of the logger, or {@code null} for a marker
 * @param message the message of the line
 * @param stackTrace the stack trace of the exception logged with the line, if any
 * @param marker whether the line is not from the application but a note about the logs
 *               themselves, such as a restart of the application
 */
@Internal
public record LogLine(long time, @Nullable String level, @Nullable String logger, String message, @Nullable String stackTrace, boolean marker) {

    static LogLine marker(String message) {
        return new LogLine(System.currentTimeMillis(), null, null, message, null, true);
    }

}
