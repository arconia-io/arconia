package io.arconia.dev.ui.server.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for the Dev UI.
 */
@ConfigurationProperties(prefix = DevUiProperties.CONFIG_PREFIX)
class DevUiProperties {

    static final String CONFIG_PREFIX = "arconia.dev.ui";

    /**
     * Whether to enable the Dev UI.
     */
    private boolean enabled = true;

    /**
     * Configuration for the welcome page and the error pages of the Dev UI.
     */
    private final ErrorPages errorPages = new ErrorPages();

    /**
     * Configuration for the observations of the requests to the Dev UI.
     */
    private final Observations observations = new Observations();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public ErrorPages getErrorPages() {
        return errorPages;
    }

    public Observations getObservations() {
        return observations;
    }

    /**
     * Configuration for the welcome page and the error pages of the Dev UI.
     */
    public static class ErrorPages {

        /**
         * Whether to show the welcome page and the error pages of the Dev UI in place of the
         * whitelabel error page.
         */
        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

    }

    /**
     * Configuration for the observations of the requests to the Dev UI.
     */
    public static class Observations {

        /**
         * Whether to include the requests to the Dev UI in the metrics and traces of the
         * application.
         */
        private boolean enabled = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

    }

}
