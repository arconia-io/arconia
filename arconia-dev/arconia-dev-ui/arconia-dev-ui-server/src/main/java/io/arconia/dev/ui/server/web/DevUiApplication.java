package io.arconia.dev.ui.server.web;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import jakarta.servlet.http.HttpServletRequest;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.info.GitProperties;
import org.springframework.boot.info.JavaInfo;
import org.springframework.boot.info.OsInfo;
import org.springframework.boot.info.ProcessInfo;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.util.Assert;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Internal;
import io.arconia.dev.ui.api.Card;
import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;

/**
 * The application the Dev UI is part of.
 */
@Internal
public final class DevUiApplication {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private static final DateTimeFormatter TIME_OF_DAY_FORMAT = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH).withZone(ZoneId.systemDefault());

    private final ApplicationContext applicationContext;

    private final AtomicBoolean restarting = new AtomicBoolean();

    private final BooleanSupplier restartAvailable;

    private final Consumer<Runnable> restarter;

    public DevUiApplication(ApplicationContext applicationContext) {
        this(applicationContext, () -> DevToolsRestart.isAvailable(applicationContext.getClassLoader()), DevToolsRestart::restart);
    }

    /**
     * Creates the application with what tells whether it can be restarted and the function that
     * restarts it. That function receives a callback to run when the restart fails. Spring Boot
     * DevTools provides the real ones, and tests provide their own.
     */
    DevUiApplication(ApplicationContext applicationContext, BooleanSupplier restartAvailable, Consumer<Runnable> restarter) {
        Assert.notNull(applicationContext, "applicationContext cannot be null");
        this.applicationContext = applicationContext;
        this.restartAvailable = restartAvailable;
        this.restarter = restarter;
    }

    /**
     * The name of the application.
     */
    String name() {
        String name = environment().getProperty("spring.application.name");
        if (StringUtils.hasText(name)) {
            return name;
        }
        Class<?> mainClass = mainClass();
        return (mainClass != null) ? mainClass.getSimpleName() : "Application";
    }

    /**
     * The version of the application, when it is known.
     */
    @Nullable
    String version() {
        String version = environment().getProperty("spring.application.version");
        if (StringUtils.hasText(version)) {
            return version;
        }
        BuildProperties build = this.applicationContext.getBeanProvider(BuildProperties.class).getIfAvailable();
        return (build != null) ? build.getVersion() : null;
    }

    /**
     * The start time of the application, in milliseconds since the epoch. It identifies one
     * run of the application: the value changes when the application restarts, as with
     * Spring Boot DevTools after a code change.
     */
    long startedAt() {
        return this.applicationContext.getStartupDate();
    }

    /**
     * Whether the application can be restarted from the Dev UI,
     * which requires Spring Boot DevTools.
     */
    boolean canRestart() {
        return this.restartAvailable.getAsBoolean();
    }

    /**
     * Restarts the application. Calling it again while a restart is in progress does nothing.
     */
    void restart() {
        if (this.restarting.compareAndSet(false, true)) {
            this.restarter.accept(() -> this.restarting.set(false));
        }
    }

    /**
     * The overview of the application as it is now.
     */
    Overview overview(HttpServletRequest request) {
        JavaInfo java = new JavaInfo();

        List<Fact> facts = new ArrayList<>();
        facts.add(new Fact("Spring Boot", SpringBootVersion.getVersion()));
        String arconiaVersion = DevUiHelp.arconiaVersion();
        if (StringUtils.hasText(arconiaVersion)) {
            facts.add(new Fact("Arconia", arconiaVersion));
        }
        facts.add(new Fact("Java", java.getVersion()));
        facts.add(new Fact("Port", String.valueOf(request.getLocalPort())));
        facts.add(new Fact("Profiles", profiles()));

        return new Overview(name(), version(), startTime(Instant.ofEpochMilli(startedAt()), LocalDate.now()), List.copyOf(facts),
                List.of(applicationCard(), springCard(request), javaCard(java), systemCard()));
    }

    private Card applicationCard() {
        List<CardItem> items = new ArrayList<>();
        items.add(InfoItem.of("Name", name()));
        addIfKnown(items, "Version", version());
        BuildProperties build = applicationContext.getBeanProvider(BuildProperties.class).getIfAvailable();
        if (build != null) {
            addIfKnown(items, "Group", build.getGroup());
            addIfKnown(items, "Artifact", build.getArtifact());
            if (build.getTime() != null) {
                items.add(InfoItem.of("Built", TIME_FORMAT.format(build.getTime())));
            }
        }
        GitProperties git = applicationContext.getBeanProvider(GitProperties.class).getIfAvailable();
        if (git != null) {
            addIfKnown(items, "Branch", git.getBranch());
            addIfKnown(items, "Commit", git.getShortCommitId());
        }
        Class<?> mainClass = mainClass();
        if (mainClass != null) {
            items.add(InfoItem.of("Main class", mainClass.getName()));
        }
        if (AutoConfigurationPackages.has(applicationContext)) {
            items.add(InfoItem.of("Packages", AutoConfigurationPackages.get(this.applicationContext)));
        }
        return Card.builder().id("application").title("Application").icon("app-window").items(items).build();
    }

    private Card springCard(HttpServletRequest request) {
        Environment environment = environment();
        List<CardItem> items = new ArrayList<>();
        items.add(InfoItem.of("Spring Boot", SpringBootVersion.getVersion()));
        addIfKnown(items, "Arconia", DevUiHelp.arconiaVersion());
        items.add(InfoItem.of("Profiles", profiles()));
        items.add(InfoItem.of("Port", String.valueOf(request.getLocalPort())));
        items.add(InfoItem.of("Virtual threads", environment.getProperty("spring.threads.virtual.enabled", Boolean.class, false) ? "Enabled" : "Disabled"));
        items.add(InfoItem.of("DevTools", DevToolsRestart.isPresent(this.applicationContext.getClassLoader()) ? "Present" : "Not present"));
        return Card.builder().id("spring").title("Spring").icon("leaf").items(items).build();
    }

    /**
     * Some vendors give their distribution its own version, such as GraalVM. The runtime
     * entry already includes the full build, so the virtual machine is not listed separately.
     */
    private static Card javaCard(JavaInfo java) {
        List<CardItem> items = new ArrayList<>();
        items.add(InfoItem.of("Version", java.getVersion()));
        items.add(InfoItem.of("Vendor", java.getVendor().getName()));
        addIfKnown(items, "Vendor version", java.getVendor().getVersion());
        items.add(InfoItem.of("Runtime", java.getRuntime().getName() + " " + java.getRuntime().getVersion()));
        return Card.builder().id("java").title("Java").icon("coffee").items(items).build();
    }

    private static Card systemCard() {
        OsInfo os = new OsInfo();
        ProcessInfo process = new ProcessInfo();
        return Card.builder().id("system").title("System").icon("laptop").items(List.of(
                InfoItem.of("Operating system", os.getName() + " " + os.getVersion()),
                InfoItem.of("Architecture", os.getArch()),
                InfoItem.of("Process ID", String.valueOf(process.getPid())),
                InfoItem.of("Working directory", process.getWorkingDirectory()),
                InfoItem.of("Time zone", process.getTimezone().getId()),
                InfoItem.of("Processors", String.valueOf(process.getCpus())))).build();
    }

    private static void addIfKnown(List<CardItem> items, String label, @Nullable String value) {
        if (StringUtils.hasText(value)) {
            items.add(InfoItem.of(label, value));
        }
    }

    private Environment environment() {
        return applicationContext.getEnvironment();
    }

    private String profiles() {
        String[] profiles = environment().getActiveProfiles();
        return (profiles.length > 0) ? String.join(", ", profiles) : "None";
    }

    private @Nullable Class<?> mainClass() {
        for (String beanName : applicationContext.getBeanNamesForAnnotation(SpringBootConfiguration.class)) {
            Class<?> type = applicationContext.getType(beanName);
            if (type != null) {
                return ClassUtils.getUserClass(type);
            }
        }
        return null;
    }

    /**
     * The start time of the application as a time of day, with the date when it was not today.
     */
    static String startTime(Instant start, LocalDate today) {
        String time = TIME_OF_DAY_FORMAT.format(start);
        if (LocalDate.ofInstant(start, ZoneId.systemDefault()).equals(today)) {
            return time;
        }
        return DAY_FORMAT.format(start) + ", " + time;
    }

    record Overview(String name, @Nullable String version, String startedAt, List<Fact> facts, List<Card> cards) {}

    record Fact(String label, String value) {}

}
