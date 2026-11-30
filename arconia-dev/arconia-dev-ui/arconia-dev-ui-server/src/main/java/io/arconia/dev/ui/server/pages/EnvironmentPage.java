package io.arconia.dev.ui.server.pages;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.endpoint.SanitizingFunction;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.origin.Origin;
import org.springframework.boot.origin.OriginLookup;
import org.springframework.boot.origin.SystemEnvironmentOrigin;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Internal;
import io.arconia.dev.ui.api.DevUiSection;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The Dev UI page that shows the environment of the application: its property sources, in
 * the order Spring reads them, with every property each source holds. When several sources
 * hold the same property, the first one wins, and the page marks the others as overridden.
 */
@Internal
public final class EnvironmentPage {

    private static final Logger logger = LoggerFactory.getLogger(EnvironmentPage.class);

    /**
     * The name Spring Boot gives to the property source of a configuration file. It contains
     * the description of the file in quotes and, for a file with several documents, the
     * number of the document.
     */
    private static final Pattern CONFIG_FILE_SOURCE = Pattern.compile("Config resource '(.+?)' via location '.*?'( \\(document #\\d+\\))?");

    private static final Pattern RESOURCE_PATH = Pattern.compile(".*\\[(.+)]");

    private EnvironmentPage() {}

    /**
     * Creates the page for the given environment. The sanitizing functions are those the
     * application defines to mark values as sensitive.
     */
    public static TablePage create(ConfigurableEnvironment environment, Collection<SanitizingFunction> sanitizingFunctions) {
        Assert.notNull(environment, "environment cannot be null");
        Assert.notNull(sanitizingFunctions, "sanitizingFunctions cannot be null");
        SensitiveProperties sensitiveProperties = new SensitiveProperties(sanitizingFunctions);
        return TablePage.builder()
                .id("environment")
                .title("Environment")
                .icon("gallery-vertical-end")
                .section(DevUiSection.CONFIGURATION)
                .order(-90)
                .columns(List.of("Property", "Value", "Status", "Source"))
                .filterColumn("Source")
                .rows(() -> rows(environment, sensitiveProperties))
                .build();
    }

    private static List<TableRow> rows(ConfigurableEnvironment environment, SensitiveProperties sensitiveProperties) {
        List<TableRow> rows = new ArrayList<>();
        List<EarlierSource> earlierSources = new ArrayList<>();
        int position = 0;
        for (PropertySource<?> propertySource : environment.getPropertySources()) {
            position++;
            // Spring Boot adds this source as a view over all the others. It holds nothing itself.
            if (ConfigurationPropertySources.isAttachedConfigurationPropertySource(propertySource)) {
                continue;
            }
            if (propertySource instanceof EnumerablePropertySource<?> enumerableSource) {
                try {
                    addRows(rows, enumerableSource, position, earlierSources, sensitiveProperties);
                } catch (RuntimeException ex) {
                    logger.debug("Cannot read the property source '{}'", propertySource.getName(), ex);
                }
            }
            earlierSources.add(new EarlierSource(propertySource, ConfigurationPropertySource.from(propertySource)));
        }
        return rows;
    }

    private static void addRows(List<TableRow> rows, EnumerablePropertySource<?> propertySource, int position,
            List<EarlierSource> earlierSources, SensitiveProperties sensitiveProperties
    ) {
        String source = sourceName(propertySource.getName());
        String[] names = propertySource.getPropertyNames().clone();
        Arrays.sort(names, String.CASE_INSENSITIVE_ORDER);
        for (String name : names) {
            String value = String.valueOf(propertySource.getProperty(name));
            String effectiveSource = overridingSource(name, earlierSources);
            List<InfoItem> details = new ArrayList<>();
            if (!source.equals(propertySource.getName())) {
                details.add(InfoItem.of("Source", propertySource.getName()));
            }
            // Where in a file the property is set. The origin of an environment variable only
            // repeats its name, which the row already shows.
            Origin origin = OriginLookup.getOrigin(propertySource, name);
            if (origin != null && !(origin instanceof SystemEnvironmentOrigin)) {
                details.add(InfoItem.of("Origin", origin.toString()));
            }
            if (effectiveSource != null) {
                details.add(InfoItem.of("Overridden by", effectiveSource));
            }
            rows.add(TableRow.builder()
                    .id(position + ":" + name)
                    .cells(List.of(TableCell.text(name),
                            sensitiveProperties.isSensitive(propertySource, name, value) ? TableCell.secret(value) : TableCell.text(value),
                            TableCell.text((effectiveSource == null) ? "Effective" : "Overridden"),
                            TableCell.text(source)))
                    .details(details)
                    .build());
        }
    }

    /**
     * Returns the earlier source that holds the property with the given name, if any. That
     * source is where Spring takes the value from. Each source is read the way Spring Boot
     * reads it when binding configuration, so that the environment variables
     * {@code SERVER_PORT} and {@code SPRING_MAIN_LOGSTARTUPINFO} override {@code server.port}
     * and {@code spring.main.log-startup-info}.
     */
    private static @Nullable String overridingSource(String name, List<EarlierSource> earlierSources) {
        ConfigurationPropertyName configurationName = ConfigurationPropertyName.ofIfValid(name);
        for (EarlierSource earlierSource : earlierSources) {
            try {
                if (earlierSource.holds(name, configurationName)) {
                    return sourceName(earlierSource.source().getName());
                }
            } catch (RuntimeException ex) {
                logger.debug("Cannot read the property source '{}'", earlierSource.source().getName(), ex);
            }
        }
        return null;
    }

    /**
     * A source that Spring reads before another one, together with the view Spring Boot uses
     * to read it when binding configuration. Not every source has such a view.
     */
    private record EarlierSource(PropertySource<?> source, @Nullable ConfigurationPropertySource configurationSource) {

        boolean holds(String name, @Nullable ConfigurationPropertyName configurationName) {
            if (this.source.containsProperty(name)) {
                return true;
            }
            return this.configurationSource != null && configurationName != null
                    && this.configurationSource.getConfigurationProperty(configurationName) != null;
        }

    }

    /**
     * The name to show for a source. It is the name Spring gives it, which the Spring
     * documentation uses too. The exception is a configuration file: its source name is a
     * sentence about where the file was found, so the file name is shown instead.
     */
    static String sourceName(String name) {
        Matcher configFile = CONFIG_FILE_SOURCE.matcher(name);
        if (!configFile.matches()) {
            return name;
        }
        String resource = configFile.group(1);
        Matcher path = RESOURCE_PATH.matcher(resource);
        String file = path.matches() ? path.group(1).substring(path.group(1).lastIndexOf('/') + 1) : resource;
        return file + Objects.requireNonNullElse(configFile.group(2), "");
    }

}
