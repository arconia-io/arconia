package io.arconia.core.bootstrap;

import java.io.File;
import java.time.Duration;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.Mockito.mockStatic;

/**
 * Unit tests for {@link BootstrapModeDetector}.
 */
@TestMethodOrder(MethodOrderer.Random.class)
class BootstrapModeDetectorTests {

    private static final StackTraceElement[] CLEAN_STACK_TRACE = {
        new StackTraceElement("com.example.Application", "main", "Application.java", 10),
        new StackTraceElement("java.lang.Thread", "run", "Thread.java", 748)
    };

    private static final String DEVELOPMENT_CLASS_PATH = "/home/user/demo/build/classes/java/main";

    private static final String PACKAGED_CLASS_PATH = "/app/demo.jar";

    private static final String DEVTOOLS_PACKAGE = "org.springframework.boot.devtools.";

    @Nullable
    private MockedStatic<BootstrapModeDetector> mockedBootstrapModeDetector;
    @Nullable
    private String originalArconiaBootstrapModeProperty;

    @BeforeEach
    void setUp() {
        BootstrapModeDetector.clearCache();

        // Capture original system property
        originalArconiaBootstrapModeProperty = System.getProperty(BootstrapMode.SYSTEM_PROPERTY);
        System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
    }

    @AfterEach
    void tearDown() {
        // Restore original system property
        if (originalArconiaBootstrapModeProperty == null) {
            System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
        } else {
            System.setProperty(BootstrapMode.SYSTEM_PROPERTY, originalArconiaBootstrapModeProperty);
        }
        originalArconiaBootstrapModeProperty = null;

        // Clean up mocks
        if (mockedBootstrapModeDetector != null) {
            mockedBootstrapModeDetector.close();
        }

        BootstrapModeDetector.clearCache();
    }

    // ARCONIA

    @ParameterizedTest
    @ValueSource(strings = {"DEV", "TEST", "PROD"})
    void whenArconiaBootstrapModePropertyIsSet(String modeValue) {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, modeValue);
        assertThat(BootstrapModeDetector.detect()).isEqualTo(BootstrapMode.valueOf(modeValue));
    }

    @Test
    void explicitModeTakesPrecedenceOverCachedMode() {
        // The detected mode is cached.
        assertThat(BootstrapModeDetector.detect()).isEqualTo(BootstrapMode.TEST);

        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "dev");
        assertThat(BootstrapModeDetector.detect()).isEqualTo(BootstrapMode.DEV);
    }

    @Test
    void explicitModeIsNotCached() {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "dev");
        assertThat(BootstrapModeDetector.detect()).isEqualTo(BootstrapMode.DEV);

        System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
        assertThat(BootstrapModeDetector.detect()).isEqualTo(BootstrapMode.TEST);
    }

    @Test
    void whenArconiaBootstrapModePropertyIsSetToInvalidDefaultsToProduction() {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "INVALID_MODE");
        assertThat(BootstrapModeDetector.detect()).isEqualTo(BootstrapMode.PROD);
    }

    // TEST (StackTrace)

    @ParameterizedTest
    @ValueSource(strings = {
        "org.junit.runners.ParentRunner",
        "org.junit.platform.engine.support.hierarchical.NodeTestTask",
        "org.junit.jupiter.engine.execution.InvocationInterceptorChain",
        "org.springframework.boot.test.context.SpringBootTestContextBootstrapper",
        "org.testng.TestRunner",
        "io.cucumber.core.runtime.Runtime",
        "cucumber.runtime.Runtime"
    })
    void testModeWhenTestFrameworkInStackTrace(String className) {
        StackTraceElement[] testStackTrace = new StackTraceElement[] {
            new StackTraceElement("com.example.MyClass", "myMethod", "MyClass.java", 42),
            new StackTraceElement(className, "run", "Runner.java", 100)
        };
        assertThat(BootstrapModeDetector.detect(testStackTrace)).isEqualTo(BootstrapMode.TEST);
    }

    @Test
    void testModeWhenDetectedOnThreadStartedByJUnitJupiter() {
        // The assertion runs its body on another thread, whose call stack has only JUnit Jupiter frames.
        BootstrapMode mode = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> BootstrapModeDetector.detect());
        assertThat(mode).isEqualTo(BootstrapMode.TEST);
    }

    @Test
    void testModeOverridesNativeContextWhenTestFrameworkInStackTrace() {
        StackTraceElement[] testStackTrace = new StackTraceElement[] {
            new StackTraceElement("org.junit.runners.ParentRunner", "run", "ParentRunner.java", 363),
            new StackTraceElement("com.example.TestClass", "testMethod", "TestClass.java", 42)
        };

        mockNativeContext(true);
        assertThat(BootstrapModeDetector.detect(testStackTrace)).isEqualTo(BootstrapMode.TEST);
    }

    @Test
    void testModeOverridesDevelopmentContextWhenTestFrameworkInStackTrace() {
        StackTraceElement[] testStackTrace = new StackTraceElement[] {
            new StackTraceElement("org.springframework.boot.test.context.SpringBootTestContextBootstrapper",
                    "buildTestContext", "SpringBootTestContextBootstrapper.java", 99),
            new StackTraceElement("com.example.TestClass", "testMethod", "TestClass.java", 42)
        };

        mockDevelopmentContext(true);
        assertThat(BootstrapModeDetector.detect(testStackTrace)).isEqualTo(BootstrapMode.TEST);
    }

    // PROD (StackTrace)

    @Test
    void prodModeWhenAotProcessorInStackTrace() {
        StackTraceElement[] testStackTrace = new StackTraceElement[] {
            new StackTraceElement("org.springframework.boot.SpringApplicationAotProcessor",
                    "process", "SpringApplicationAotProcessor.java", 107)
        };
        assertThat(BootstrapModeDetector.detect(testStackTrace)).isEqualTo(BootstrapMode.PROD);
    }

    @Test
    void prodModeWhenAotProcessorOverridesNativeAndDevelopmentContext() {
        StackTraceElement[] aotStackTrace = new StackTraceElement[] {
            new StackTraceElement("org.springframework.boot.SpringApplicationAotProcessor",
                    "process", "SpringApplicationAotProcessor.java", 107),
            new StackTraceElement("com.example.Application", "main", "Application.java", 10)
        };

        mockNativeContext(false);
        mockDevelopmentContext(true);
        assertThat(BootstrapModeDetector.detect(aotStackTrace)).isEqualTo(BootstrapMode.PROD);
    }

    // PROD (Native)

    @Test
    void prodModeWhenNativeContext() {
        mockNativeContext(true);
        assertThat(BootstrapModeDetector.detect(CLEAN_STACK_TRACE)).isEqualTo(BootstrapMode.PROD);
    }

    // DEV

    @Test
    void devModeWhenDevelopmentContext() {
        mockDevelopmentContext(true);
        assertThat(BootstrapModeDetector.detect(CLEAN_STACK_TRACE)).isEqualTo(BootstrapMode.DEV);
    }

    // PROD

    @Test
    void prodModeWhenNeitherNativeNorDevelopmentContext() {
        mockNativeContext(false);
        mockDevelopmentContext(false);
        assertThat(BootstrapModeDetector.detect(CLEAN_STACK_TRACE)).isEqualTo(BootstrapMode.PROD);
    }

    // DEVELOPMENT CONTEXT

    @Test
    void developmentContextWhenDevToolsIsPresent() {
        // The test class path includes DevTools, so it's found even with the class path of a packaged application.
        assertThat(BootstrapModeDetector.isDevelopmentContext(new LaunchedClassLoader(false), PACKAGED_CLASS_PATH)).isTrue();
    }

    @Test
    void developmentContextWhenAppClassLoaderAndDevelopmentClassPath() {
        assertThat(BootstrapModeDetector.isDevelopmentContext(new AppClassLoader(), DEVELOPMENT_CLASS_PATH)).isTrue();
    }

    @Test
    void notDevelopmentContextWhenAppClassLoaderAndPackagedClassPath() {
        assertThat(BootstrapModeDetector.isDevelopmentContext(new AppClassLoader(), PACKAGED_CLASS_PATH)).isFalse();
    }

    @Test
    void notDevelopmentContextWhenOtherClassLoaderAndDevelopmentClassPath() {
        assertThat(BootstrapModeDetector.isDevelopmentContext(new LaunchedClassLoader(true), DEVELOPMENT_CLASS_PATH)).isFalse();
    }

    // CACHE

    @Test
    void cacheIsUsedForSubsequentCalls() {
        StackTraceElement[] prodStackTrace = new StackTraceElement[] {
            new StackTraceElement("org.springframework.boot.SpringApplicationAotProcessor",
                    "process", "SpringApplicationAotProcessor.java", 107)
        };

        BootstrapMode firstResult = BootstrapModeDetector.detect(prodStackTrace);
        assertThat(firstResult).isEqualTo(BootstrapMode.PROD);

        // Second call with different stack trace should return cached result (PROD, not TEST).
        StackTraceElement[] testStackTrace = new StackTraceElement[] {
            new StackTraceElement("org.junit.runners.ParentRunner", "run", "ParentRunner.java", 363)
        };

        BootstrapMode secondResult = BootstrapModeDetector.detect(testStackTrace);
        assertThat(secondResult).isEqualTo(BootstrapMode.PROD);
    }

    // DEVELOPMENT CLASS PATH

    @Test
    void developmentClassPathWhenGradleOutputDirectory() {
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("/home/user/demo/build/classes/java/main")).isTrue();
    }

    @Test
    void developmentClassPathWhenMavenOutputDirectory() {
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("/home/user/demo/target/classes")).isTrue();
    }

    @Test
    void developmentClassPathWhenIntelliJOutputDirectory() {
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("/home/user/demo/out/production/classes")).isTrue();
    }

    @Test
    void developmentClassPathWhenEclipseOutputDirectory() {
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("/home/user/demo/bin/main")).isTrue();
    }

    @Test
    void developmentClassPathWhenOutputDirectoryAmongOtherEntries() {
        String classPath = String.join(File.pathSeparator, "/repo/spring-core.jar", "/home/user/demo/target/classes", "/repo/spring-boot.jar");
        assertThat(BootstrapModeDetector.isDevelopmentClassPath(classPath)).isTrue();
    }

    @Test
    void developmentClassPathWhenTrailingSeparator() {
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("/home/user/demo/target/classes/")).isTrue();
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("D:\\demo\\bin\\main\\")).isTrue();
    }

    @Test
    void developmentClassPathWhenWindowsPaths() {
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("D:\\demo\\build\\classes\\java\\main")).isTrue();
    }

    @Test
    void notDevelopmentClassPathWhenPackagedApplication() {
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("/app/demo.jar")).isFalse();
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("/app/BOOT-INF/classes")).isFalse();
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("/opt/app/lib/demo.jar:/opt/app/lib/spring-core.jar")).isFalse();
    }

    @Test
    void notDevelopmentClassPathWhenNullOrEmpty() {
        assertThat(BootstrapModeDetector.isDevelopmentClassPath(null)).isFalse();
        assertThat(BootstrapModeDetector.isDevelopmentClassPath("")).isFalse();
    }

    // EXPLICIT MODE

    @ParameterizedTest
    @CsvSource({ "DEV, DEV", "test, TEST", "Prod, PROD", "'\n dev', DEV", "'prod   \n', PROD" })
    void shouldParseValidMode(String value, BootstrapMode expected) {
        assertThat(BootstrapModeDetector.parse(value)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   ", "INVALID", "development" })
    void shouldNotParseInvalidMode(String value) {
        assertThat(BootstrapModeDetector.parse(value)).isNull();
    }

    @ParameterizedTest
    @CsvSource(nullValues = "null", value = {
            "dev, test, dev",
            "dev, null, dev",
            "null, test, test",
            "'  ', test, test",
            "null, '', null",
            "null, null, null"
    })
    void systemPropertyTakesPrecedenceOverEnvironmentVariable(String systemProperty, String environmentVariable, String expected) {
        assertThat(BootstrapModeDetector.getExplicitValue(systemProperty, environmentVariable)).isEqualTo(expected);
    }

    private void mockNativeContext(boolean isNative) {
        if (mockedBootstrapModeDetector == null) {
            mockedBootstrapModeDetector = mockStatic(BootstrapModeDetector.class, Mockito.CALLS_REAL_METHODS);
        }
        mockedBootstrapModeDetector.when(BootstrapModeDetector::isNativeContext).thenReturn(isNative);
    }

    private void mockDevelopmentContext(boolean isDevelopment) {
        if (mockedBootstrapModeDetector == null) {
            mockedBootstrapModeDetector = mockStatic(BootstrapModeDetector.class, Mockito.CALLS_REAL_METHODS);
        }
        mockedBootstrapModeDetector.when(BootstrapModeDetector::isDevelopmentContext).thenReturn(isDevelopment);
    }

    /**
     * Named like the class loader Java uses for the class path, and without DevTools.
     */
    static class AppClassLoader extends ClassLoader {

        AppClassLoader() {
            super(BootstrapModeDetectorTests.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith(DEVTOOLS_PACKAGE)) {
                throw new ClassNotFoundException(name);
            }
            return super.loadClass(name, resolve);
        }

    }

    /**
     * Named like the class loader of a packaged Spring Boot application, with or without DevTools.
     */
    static class LaunchedClassLoader extends ClassLoader {

        private final boolean hideDevTools;

        LaunchedClassLoader(boolean hideDevTools) {
            super(BootstrapModeDetectorTests.class.getClassLoader());
            this.hideDevTools = hideDevTools;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (hideDevTools && name.startsWith(DEVTOOLS_PACKAGE)) {
                throw new ClassNotFoundException(name);
            }
            return super.loadClass(name, resolve);
        }

    }

}
