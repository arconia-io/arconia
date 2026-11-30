package io.arconia.dev.ui.server.pages;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.actuate.endpoint.SanitizingFunction;
import org.springframework.boot.configurationmetadata.ConfigurationMetadataProperty;
import org.springframework.boot.configurationmetadata.ConfigurationMetadataRepository;
import org.springframework.boot.configurationmetadata.ConfigurationMetadataRepositoryJsonBuilder;
import org.springframework.boot.configurationmetadata.Deprecation;
import org.springframework.boot.context.properties.source.ConfigurationProperty;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertyState;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.IterableConfigurationPropertySource;
import org.springframework.boot.origin.Origin;
import org.springframework.boot.origin.PropertySourceOrigin;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.util.function.SingletonSupplier;

import io.arconia.core.annotations.Internal;
import io.arconia.dev.ui.api.DevUiSection;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The Dev UI page that shows the configuration properties of the application: every property
 * that the application and its libraries document, with its value, whether that value is the
 * default or was set, and where it was set.
 * <p>
 * The properties and their details (description, type, default value, deprecation) come from
 * the configuration metadata that each library ships in its jar. The values come from the
 * environment and are looked up the way Spring Boot binds them, so that the environment
 * variable {@code SERVER_PORT} gives the value of {@code server.port}.
 * <p>
 * A property that is set but not documented is listed too, because the application may read
 * it. The exceptions are system properties, environment variables, and what Spring Boot
 * writes about the running application, such as the port it listens on. Most of those are
 * not configuration, and the Environment page shows them all. They are listed here only when
 * they set a documented property.
 * <p>
 * A documented property that holds several values, such as the logger levels, can be set one
 * entry at a time. In that case its entries are listed, each with the description of the
 * property. The property itself is not listed, because it has no value of its own.
 */
@Internal
public final class PropertiesPage {

    private static final Logger logger = LoggerFactory.getLogger(PropertiesPage.class);

    private static final String METADATA_LOCATION = "classpath*:META-INF/spring-configuration-metadata.json";

    /**
     * The names of the sources that don't hold configuration: those of the JVM and of the
     * operating system, and those Spring Boot writes to while the application starts.
     */
    private static final Set<String> SOURCES_NOT_ABOUT_CONFIGURATION = Set.of("systemProperties", "systemEnvironment", "server.ports",
            "Management Server", "applicationInfo");

    private static final String SET = "Set";

    private static final String DEFAULT = "Default";

    private static final String NOT_DOCUMENTED = "Not documented";

    private PropertiesPage() {}

    /**
     * Creates the page for the given environment, using the configuration metadata found by
     * the given class loader. The sanitizing functions are those the application defines to
     * mark values as sensitive.
     */
    public static TablePage create(ConfigurableEnvironment environment, @Nullable ClassLoader classLoader,
            Collection<SanitizingFunction> sanitizingFunctions
    ) {
        Assert.notNull(environment, "environment cannot be null");
        Assert.notNull(sanitizingFunctions, "sanitizingFunctions cannot be null");
        SensitiveProperties sensitiveProperties = new SensitiveProperties(sanitizingFunctions);
        // The metadata comes from the jars of the application, which don't change while it runs.
        SingletonSupplier<Metadata> metadata = SingletonSupplier.of(() -> loadMetadata(classLoader));
        return TablePage.builder()
                .id("properties")
                .title("Properties")
                .icon("file-sliders")
                .section(DevUiSection.CONFIGURATION)
                .order(-100)
                .columns(List.of("Property", "Value", "Status", "Source"))
                .filterColumn("Status")
                .rows(() -> rows(environment, metadata.obtain(), sensitiveProperties))
                .build();
    }

    /**
     * The properties that the application and its libraries document, with the class that
     * declares each one, when the metadata includes it.
     */
    private record Metadata(Map<String, ConfigurationMetadataProperty> properties, Map<String, String> declaringTypes) {}

    private static Metadata loadMetadata(@Nullable ClassLoader classLoader) {
        ConfigurationMetadataRepositoryJsonBuilder builder = ConfigurationMetadataRepositoryJsonBuilder.create();
        try {
            for (Resource resource : new PathMatchingResourcePatternResolver(classLoader).getResources(METADATA_LOCATION)) {
                try (InputStream inputStream = resource.getInputStream()) {
                    builder.withJsonResource(inputStream);
                } catch (IOException | RuntimeException ex) {
                    logger.debug("Cannot read the configuration metadata in '{}'", resource, ex);
                }
            }
        } catch (IOException ex) {
            logger.debug("Cannot look for configuration metadata", ex);
        }
        ConfigurationMetadataRepository repository = builder.build();
        Map<String, String> declaringTypes = new HashMap<>();
        repository.getAllGroups().values().forEach(group -> group.getSources().values().forEach(source -> {
            if (StringUtils.hasText(source.getType())) {
                source.getProperties().keySet().forEach(id -> declaringTypes.putIfAbsent(id, source.getType()));
            }
        }));
        return new Metadata(repository.getAllProperties(), declaringTypes);
    }

    private static List<TableRow> rows(ConfigurableEnvironment environment, Metadata metadata,
            SensitiveProperties sensitiveProperties
    ) {
        List<ConfigurationPropertySource> sources = new ArrayList<>();
        ConfigurationPropertySources.from(environment.getPropertySources()).forEach(sources::add);
        // Sorted whatever the case, but told apart by it: the key of a map entry keeps its case,
        // and Spring Boot treats keys that differ only in case as different entries.
        Map<String, TableRow> rows = new TreeMap<>(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        metadata.properties().forEach((id, property) -> {
            ConfigurationPropertyName name = ConfigurationPropertyName.ofIfValid(id);
            ConfigurationProperty value = (name != null) ? find(name, sources) : null;
            if (value != null) {
                rows.put(id, setRow(id, property, value, metadata, environment, sensitiveProperties));
            } else if (!isRemoved(property) && (name == null || !isSetThroughEntries(name, sources))) {
                rows.put(id, defaultRow(id, property, metadata, sensitiveProperties));
            }
        });
        for (ConfigurationPropertySource source : sources) {
            if (source instanceof IterableConfigurationPropertySource iterableSource) {
                addUndocumentedProperties(rows, iterableSource, sources, metadata, environment, sensitiveProperties);
            }
        }
        return List.copyOf(rows.values());
    }

    /**
     * Whether a source holds entries of a property that has no value under its own name. For
     * example, the level of one logger is an entry of the logger levels property.
     */
    private static boolean isSetThroughEntries(ConfigurationPropertyName name, List<ConfigurationPropertySource> sources) {
        for (ConfigurationPropertySource source : sources) {
            try {
                if (source.containsDescendantOf(name) == ConfigurationPropertyState.PRESENT) {
                    return true;
                }
            } catch (RuntimeException ex) {
                logger.debug("Cannot read the property source '{}'", sourceName(source), ex);
            }
        }
        return false;
    }

    /**
     * Adds the properties of a source that the metadata doesn't document directly. A property
     * that is an entry of a documented property, such as the level of a logger, gets the
     * description of that property.
     */
    private static void addUndocumentedProperties(Map<String, TableRow> rows, IterableConfigurationPropertySource source,
            List<ConfigurationPropertySource> sources, Metadata metadata,
            ConfigurableEnvironment environment, SensitiveProperties sensitiveProperties
    ) {
        boolean aboutConfiguration = !SOURCES_NOT_ABOUT_CONFIGURATION.contains(sourceName(source));
        try {
            source.stream().forEach(name -> {
                String id = name.toString();
                if (rows.containsKey(id)) {
                    return;
                }
                ConfigurationMetadataProperty parent = documentedParent(name, metadata);
                ConfigurationProperty value = (parent != null || aboutConfiguration) ? find(name, sources) : null;
                if (value != null) {
                    rows.put(id, setRow(id, parent, value, metadata, environment, sensitiveProperties));
                }
            });
        } catch (RuntimeException ex) {
            logger.debug("Cannot read the property source '{}'", sourceName(source), ex);
        }
    }

    private static @Nullable ConfigurationMetadataProperty documentedParent(ConfigurationPropertyName name, Metadata metadata) {
        for (ConfigurationPropertyName parent = name.getParent(); !parent.isEmpty(); parent = parent.getParent()) {
            ConfigurationMetadataProperty property = metadata.properties().get(parent.toString());
            if (property != null) {
                return property;
            }
        }
        return null;
    }

    /**
     * The value of a property, taken from the first source that holds it, as in Spring Boot.
     */
    private static @Nullable ConfigurationProperty find(ConfigurationPropertyName name, List<ConfigurationPropertySource> sources) {
        for (ConfigurationPropertySource source : sources) {
            try {
                ConfigurationProperty property = source.getConfigurationProperty(name);
                if (property != null) {
                    return property;
                }
            } catch (RuntimeException ex) {
                logger.debug("Cannot read the property '{}' from the source '{}'", name, sourceName(source), ex);
            }
        }
        return null;
    }

    private static TableRow setRow(String id, @Nullable ConfigurationMetadataProperty property, ConfigurationProperty value,
            Metadata metadata, ConfigurableEnvironment environment, SensitiveProperties sensitiveProperties
    ) {
        String rawValue = String.valueOf(value.getValue());
        String resolvedValue = resolve(rawValue, environment);
        String source = sourceName(value.getSource());
        PropertySource<?> propertySource = (value.getSource() != null
                && value.getSource().getUnderlyingSource() instanceof PropertySource<?> underlyingSource) ? underlyingSource : null;
        boolean sensitive = sensitiveProperties.isSensitive(propertySource, id, resolvedValue);
        // The most important details come first, then those the developer can act on, and
        // finally the reference information about the property.
        List<InfoItem> details = new ArrayList<>();
        addDeprecation(details, property);
        // What the value replaces: the documented default, or a note that no default is
        // documented, which is not the same as having none. When the value is sensitive, so is
        // the default.
        if (property != null && property.getDefaultValue() == null) {
            details.add(InfoItem.of("Default value", NOT_DOCUMENTED));
        } else if (property != null && !sensitive) {
            details.add(InfoItem.code("Default value", format(property.getDefaultValue())));
        }
        // The raw form of a sensitive value can contain the value itself, as a placeholder default.
        if (!rawValue.equals(resolvedValue) && !sensitive) {
            details.add(InfoItem.code("Set as", rawValue));
        }
        // Where in a file the property is set. For a source that is not a file, the origin
        // adds nothing to the name of the source.
        Origin origin = (value.getOrigin() instanceof PropertySourceOrigin sourceOrigin) ? sourceOrigin.getOrigin() : value.getOrigin();
        if (origin != null) {
            details.add(InfoItem.of("Origin", origin.toString()));
        }
        if (!isEntryThatNoEnvironmentVariableCanSet(value, property, source)) {
            addEnvironmentVariable(details, id, property);
        }
        addReference(details, property, metadata);
        String friendlySource = EnvironmentPage.sourceName(source);
        return TableRow.builder()
                .id(id)
                .cells(List.of(TableCell.text(id),
                        sensitive ? TableCell.secret(resolvedValue) : TableCell.text(resolvedValue),
                        TableCell.text(SET),
                        TableCell.text(friendlySource)))
                .description(description(property))
                .details(details)
                .build();
    }

    private static TableRow defaultRow(String id, ConfigurationMetadataProperty property, Metadata metadata,
            SensitiveProperties sensitiveProperties) {
        List<InfoItem> details = new ArrayList<>();
        addDeprecation(details, property);
        if (property.getDefaultValue() == null) {
            details.add(InfoItem.of("Default value", NOT_DOCUMENTED));
        }
        addEnvironmentVariable(details, id, property);
        addReference(details, property, metadata);
        String defaultValue = (property.getDefaultValue() != null) ? format(property.getDefaultValue()) : "";
        return TableRow.builder()
                .id(id)
                .cells(List.of(TableCell.text(id),
                        // A property without a documented default has nothing to hide.
                        (!defaultValue.isEmpty() && sensitiveProperties.isSensitive(null, id, defaultValue)) ? TableCell.secret(defaultValue)
                                : TableCell.text(defaultValue),
                        TableCell.text(DEFAULT),
                        TableCell.text("")))
                .description(description(property))
                .details(details)
                .build();
    }

    /**
     * The documented description of the property, or a note that it is not documented.
     */
    private static @Nullable String description(@Nullable ConfigurationMetadataProperty property) {
        if (property == null) {
            return "This property is not documented by the application or its libraries.";
        }
        return StringUtils.hasText(property.getDescription()) ? property.getDescription() : null;
    }

    /**
     * Adds the reference information of a documented property: its type, its suggested
     * values, and the class that declares it.
     */
    private static void addReference(List<InfoItem> details, @Nullable ConfigurationMetadataProperty property, Metadata metadata) {
        if (property == null) {
            return;
        }
        if (StringUtils.hasText(property.getType())) {
            details.add(InfoItem.code("Type", shortType(property.getType())));
        }
        List<String> allowedValues = property.getHints().getValueHints().stream()
                .map(hint -> String.valueOf(hint.getValue()))
                .toList();
        if (!allowedValues.isEmpty()) {
            details.add(InfoItem.code("Suggested values", allowedValues));
        }
        String declaringType = metadata.declaringTypes().get(property.getId());
        if (declaringType != null) {
            details.add(InfoItem.code("Declared in", declaringType));
        }
    }

    private static final Pattern PACKAGE = Pattern.compile("\\b(?:[a-z_][a-z0-9_]*\\.)++(?=[A-Z])");

    /**
     * A type as it would be written in code, without package names, which make it long
     * without adding much: {@code java.util.Map<java.lang.String,java.lang.String>} becomes
     * {@code Map<String, String>}. A nested class is written with a period.
     */
    static String shortType(String type) {
        return PACKAGE.matcher(type).replaceAll("").replace('$', '.').replaceAll(",\\s*", ", ");
    }

    /**
     * A property name in the Spring Boot canonical form, including list indexes: lowercase
     * letters and digits, separated by periods and dashes.
     */
    private static final Pattern CANONICAL_NAME = Pattern.compile("[a-z0-9]+(?:[.-][a-z0-9]+|\\[\\d+])*+");

    /**
     * Adds the environment variable that sets the property, when its name can be derived
     * from the name of the property.
     */
    private static void addEnvironmentVariable(List<InfoItem> details, String property, @Nullable ConfigurationMetadataProperty documented) {
        if (!CANONICAL_NAME.matcher(property).matches()) {
            return;
        }
        // No variable sets a whole map. Each entry has its own variable, named after its key.
        boolean map = documented != null && property.equals(documented.getId()) && documented.getType() != null
                && documented.getType().startsWith(Map.class.getName());
        details.add(InfoItem.code("Environment variable", environmentVariable(property) + (map ? "_<KEY>" : "")));
    }

    /**
     * Whether a property is a map entry whose key has an uppercase letter, such as the level
     * of the logger of a class. Spring Boot lowercases the name of an environment variable
     * before binding it, so no environment variable can produce such a key. The key is
     * checked in its original form, as written where the property is set. In an environment
     * variable the whole key is uppercase, which carries no information.
     */
    private static boolean isEntryThatNoEnvironmentVariableCanSet(ConfigurationProperty value,
            @Nullable ConfigurationMetadataProperty parent, String source
    ) {
        if (parent == null || source.endsWith("systemEnvironment")) {
            return false;
        }
        ConfigurationPropertyName name = value.getName();
        int parentElements = ConfigurationPropertyName.of(parent.getId()).getNumberOfElements();
        for (int i = parentElements; i < name.getNumberOfElements(); i++) {
            String key = name.getElement(i, ConfigurationPropertyName.Form.ORIGINAL);
            if (!key.equals(key.toLowerCase(Locale.ENGLISH))) {
                return true;
            }
        }
        return false;
    }

    /**
     * The name of the environment variable that sets a property, following the Spring Boot
     * rules for binding from environment variables: periods become underscores, dashes are
     * removed, a list index is surrounded by underscores, and the name is uppercase.
     * For example, {@code spring.main.log-startup-info} is set by
     * {@code SPRING_MAIN_LOGSTARTUPINFO}, and {@code my.service[0].other} by
     * {@code MY_SERVICE_0_OTHER}.
     */
    static String environmentVariable(String property) {
        return property.replace('.', '_').replace('[', '_').replace("]", "").replace("-", "").toUpperCase(Locale.ENGLISH);
    }

    private static void addDeprecation(List<InfoItem> details, @Nullable ConfigurationMetadataProperty property) {
        if (property == null || !property.isDeprecated()) {
            return;
        }
        Deprecation deprecation = property.getDeprecation();
        StringBuilder text = new StringBuilder(isRemoved(property) ? "This property is no longer supported." : "This property is deprecated.");
        if (StringUtils.hasText(deprecation.getReason())) {
            text.append(' ').append(deprecation.getReason());
        }
        if (StringUtils.hasText(deprecation.getReplacement())) {
            text.append(" Use '").append(deprecation.getReplacement()).append("' instead.");
        }
        details.add(InfoItem.of("Deprecation", text.toString()));
    }

    /**
     * Whether the property is only kept in the metadata to point to its replacement. Such a
     * property is listed when the application still sets it, and left out otherwise.
     */
    private static boolean isRemoved(ConfigurationMetadataProperty property) {
        return property.isDeprecated() && property.getDeprecation().getLevel() == Deprecation.Level.ERROR;
    }

    private static String resolve(String value, ConfigurableEnvironment environment) {
        try {
            return environment.resolvePlaceholders(value);
        } catch (RuntimeException ex) {
            return value;
        }
    }

    /**
     * A default value as text. The default of a property with several values is an array.
     */
    private static String format(Object defaultValue) {
        if (defaultValue instanceof Object[] values) {
            return Arrays.stream(values).map(String::valueOf).collect(Collectors.joining(", "));
        }
        return String.valueOf(defaultValue);
    }

    private static String sourceName(@Nullable ConfigurationPropertySource source) {
        return (source != null && source.getUnderlyingSource() instanceof PropertySource<?> propertySource)
                ? propertySource.getName()
                : "";
    }

}
