package io.arconia.openfeature.provider.properties.autoconfigure;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for the feature flags defined in the configuration of the
 * application.
 */
@ConfigurationProperties(prefix = FeatureFlagsProperties.CONFIG_PREFIX)
public class FeatureFlagsProperties {

    public static final String CONFIG_PREFIX = "arconia.openfeature";

    /**
     * Feature flags, by key. Write a key that contains dots in brackets, such as "[my.flag]".
     */
    private Map<String, Flag> flags = new LinkedHashMap<>();

    public Map<String, Flag> getFlags() {
        return flags;
    }

    public void setFlags(Map<String, Flag> flags) {
        this.flags = flags;
    }

    public static class Flag {

        /**
         * Whether the flag is enabled. A flag that is not enabled is off, whatever its conditions.
         */
        private boolean enabled = true;

        /**
         * Value of the flag when it is on, converted to the type the code asks for.
         * Without a value, the flag is a boolean flag.
         */
        @Nullable
        private String value;

        /**
         * Conditions that must all hold for the flag to be on.
         */
        private final When when = new When();

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        @Nullable
        public String getValue() {
            return value;
        }

        public void setValue(@Nullable String value) {
            this.value = value;
        }

        public When getWhen() {
            return when;
        }

    }

    public static class When {

        /**
         * Tenants for which the flag is on.
         */
        @Nullable
        private List<String> tenantId;

        /**
         * Versions of the application for which the flag is on.
         */
        private final VersionRange applicationVersion = new VersionRange();

        /**
         * Period of time during which the flag is on.
         */
        private final Period period = new Period();

        /**
         * Values of other evaluation context attributes for which the flag is on, by attribute name.
         */
        @Nullable
        private Map<String, List<String>> attributes;

        @Nullable
        public List<String> getTenantId() {
            return tenantId;
        }

        public void setTenantId(@Nullable List<String> tenantId) {
            this.tenantId = tenantId;
        }

        public VersionRange getApplicationVersion() {
            return applicationVersion;
        }

        public Period getPeriod() {
            return period;
        }

        @Nullable
        public Map<String, List<String>> getAttributes() {
            return attributes;
        }

        public void setAttributes(@Nullable Map<String, List<String>> attributes) {
            this.attributes = attributes;
        }

    }

    public static class VersionRange {

        /**
         * Lowest version of the application for which the flag is on.
         */
        @Nullable
        private String from;

        /**
         * Version of the application from which the flag is no longer on.
         */
        @Nullable
        private String until;

        @Nullable
        public String getFrom() {
            return from;
        }

        public void setFrom(@Nullable String from) {
            this.from = from;
        }

        @Nullable
        public String getUntil() {
            return until;
        }

        public void setUntil(@Nullable String until) {
            this.until = until;
        }

    }

    public static class Period {

        /**
         * Moment from which the flag is on, in the ISO-8601 format with a time zone offset.
         */
        @Nullable
        private String from;

        /**
         * Moment from which the flag is no longer on, in the ISO-8601 format with a time zone
         * offset.
         */
        @Nullable
        private String until;

        @Nullable
        public String getFrom() {
            return from;
        }

        public void setFrom(@Nullable String from) {
            this.from = from;
        }

        @Nullable
        public String getUntil() {
            return until;
        }

        public void setUntil(@Nullable String until) {
            this.until = until;
        }

    }

}
