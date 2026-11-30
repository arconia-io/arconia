package io.arconia.dev.ui.server.web;

import java.time.Duration;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.devtools.restart.Restarter;
import org.springframework.util.ClassUtils;

/**
 * Restarts the application with Spring Boot DevTools.
 */
final class DevToolsRestart {

    private static final Logger logger = LoggerFactory.getLogger(DevToolsRestart.class);

    private static final String RESTARTER_CLASS = "org.springframework.boot.devtools.restart.Restarter";

    /**
     * How long to wait before restarting, so that the restart request gets its response
     * first. DevTools waits for requests in progress when it stops the application.
     */
    private static final Duration DELAY = Duration.ofMillis(250);

    private DevToolsRestart() {}

    static boolean isPresent(@Nullable ClassLoader classLoader) {
        return ClassUtils.isPresent(RESTARTER_CLASS, classLoader);
    }

    static boolean isAvailable(@Nullable ClassLoader classLoader) {
        return isPresent(classLoader) && Restart.isInUse();
    }

    static void restart(Runnable whenItFails) {
        Thread.ofVirtual().name("arconia-dev-ui-restart").start(() -> {
            try {
                Thread.sleep(DELAY);
                Restart.now();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                whenItFails.run();
            } catch (RuntimeException ex) {
                logger.warn("The application could not be restarted from the Dev UI", ex);
                whenItFails.run();
            }
        });
    }

    /**
     * Only loaded when DevTools is on the class path.
     */
    private static final class Restart {

        static boolean isInUse() {
            try {
                return Restarter.getInstance().getInitialUrls() != null;
            } catch (IllegalStateException ex) {
                // DevTools has not set up its restart support.
                return false;
            }
        }

        static void now() {
            Restarter.getInstance().restart();
        }

    }

}
