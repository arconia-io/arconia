package io.arconia.core.bootstrap;

/**
 * The mode used to bootstrap the application: during development, in tests, or in production.
 * Use {@link #detect()} to get the mode of the running application.
 */
public enum BootstrapMode {

    /**
     * The application is running during development, such as from the IDE or with the run task
     * of the build tool.
     */
    DEV,

    /**
     * The application is running in tests, including when the tests are processed ahead-of-time.
     */
    TEST,

    /**
     * The application is running in production, such as from a packaged JAR, a container image,
     * or a native image. It's also the mode when the launch isn't recognized, and when the mode
     * set explicitly isn't valid.
     */
    PROD;

    /**
     * JVM system property to set the bootstrap mode explicitly.
     */
    public static final String SYSTEM_PROPERTY = "arconia.bootstrap.mode";

    /**
     * Environment variable to set the bootstrap mode explicitly.
     */
    public static final String ENVIRONMENT_VARIABLE = "ARCONIA_BOOTSTRAP_MODE";

    /**
     * Returns the bootstrap mode of the application: the one set explicitly with the
     * {@value #SYSTEM_PROPERTY} JVM system property or the {@value #ENVIRONMENT_VARIABLE}
     * environment variable, or else the one detected with heuristics.
     */
    public static BootstrapMode detect() {
        return BootstrapModeDetector.detect();
    }

}
