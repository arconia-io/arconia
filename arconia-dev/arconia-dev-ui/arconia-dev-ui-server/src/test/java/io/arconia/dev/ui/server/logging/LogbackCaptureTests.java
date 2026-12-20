package io.arconia.dev.ui.server.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link LogbackCapture}.
 */
class LogbackCaptureTests {

    private final ApplicationLogs logs = new ApplicationLogs();

    private final Logger rootLogger = (Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);

    private final Logger logger = (Logger) LoggerFactory.getLogger("com.example.shop.CatalogService");

    @AfterEach
    void stopCapturing() {
        rootLogger.detachAppender(LogbackCapture.APPENDER_NAME);
        logger.setLevel(null);
    }

    @Test
    void lineLoggedByTheApplicationIsCaptured() {
        rootLogger.detachAppender(LogbackCapture.APPENDER_NAME);
        assertThat(LogbackCapture.start(logs)).isTrue();
        logger.setLevel(Level.INFO);

        logger.info("Loaded shelf {} with {} books", 4, 12);

        LogLine line = logs.lines().getLast();
        assertThat(line.level()).isEqualTo("INFO");
        assertThat(line.logger()).isEqualTo("com.example.shop.CatalogService");
        assertThat(line.message()).isEqualTo("Loaded shelf 4 with 12 books");
        assertThat(line.time()).isPositive();
        assertThat(line.stackTrace()).isNull();
        assertThat(line.marker()).isFalse();
    }

    /**
     * A line is often logged with the message of an exception, which can be missing. Logback
     * writes such a message as {@code null}, and so does the console.
     */
    @Test
    void lineLoggedWithoutMessageIsCapturedToo() {
        rootLogger.detachAppender(LogbackCapture.APPENDER_NAME);
        LogbackCapture.start(logs);
        IllegalStateException exception = new IllegalStateException();

        logger.error(exception.getMessage(), exception);

        assertThat(logs.lines()).hasSize(1);
        LogLine line = logs.lines().getLast();
        assertThat(line.message()).isEqualTo("null");
        assertThat(line.stackTrace()).startsWith("java.lang.IllegalStateException");
    }

    @Test
    void exceptionLoggedWithLineIsCapturedAsItsStackTrace() {
        rootLogger.detachAppender(LogbackCapture.APPENDER_NAME);
        LogbackCapture.start(logs);

        logger.error("Cannot load the shelf", new IllegalStateException("The catalog is closed", new IllegalArgumentException("No such shelf")));

        LogLine line = logs.lines().getLast();
        assertThat(line.level()).isEqualTo("ERROR");
        assertThat(line.message()).isEqualTo("Cannot load the shelf");
        assertThat(line.stackTrace())
                .startsWith("java.lang.IllegalStateException: The catalog is closed")
                .contains("\tat " + LogbackCaptureTests.class.getName())
                .contains("Caused by: java.lang.IllegalArgumentException: No such shelf");
    }

    @Test
    void textThatIsTooLongToKeepIsCut() {
        rootLogger.detachAppender(LogbackCapture.APPENDER_NAME);
        LogbackCapture.start(logs);
        logger.setLevel(Level.INFO);

        logger.info("x".repeat(LogbackCapture.MAX_LENGTH + 500));

        assertThat(logs.lines().getLast().message())
                .hasSize(LogbackCapture.MAX_LENGTH + "... (500 more characters)".length())
                .endsWith("x... (500 more characters)");
        assertThat(LogbackCapture.shortened("short")).isEqualTo("short");
    }

    @Test
    void captureIsStartedOnce() {
        rootLogger.detachAppender(LogbackCapture.APPENDER_NAME);

        assertThat(LogbackCapture.start(logs)).isTrue();
        assertThat(LogbackCapture.start(logs)).isFalse();

        logger.warn("Shelf is almost empty");
        assertThat(logs.lines()).filteredOn(line -> line.message().equals("Shelf is almost empty")).hasSize(1);
    }

}
