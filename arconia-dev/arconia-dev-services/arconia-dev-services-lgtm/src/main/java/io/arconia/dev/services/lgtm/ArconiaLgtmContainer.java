package io.arconia.dev.services.lgtm;

import java.util.List;

import org.springframework.util.StringUtils;
import org.testcontainers.grafana.LgtmStackContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A {@link LgtmStackContainer} configured for use with Arconia Dev Services.
 * <p>
 * Tempo and Prometheus read extra command line arguments from an environment variable, where
 * the Dev Service passes the arguments it needs. Arguments configured through the
 * {@code environment} property are added after them rather than replacing them, so that a
 * later argument can still override one of the Dev Service.
 */
final class ArconiaLgtmContainer extends LgtmStackContainer {

    ArconiaLgtmContainer(DockerImageName dockerImageName) {
        super(dockerImageName);
    }

    /**
     * Runs right before the container is created, once the environment configured for the Dev
     * Service has been applied.
     */
    @Override
    protected void configure() {
        super.configure();
        addArgument(LgtmDevServicesAutoConfiguration.TEMPO_EXTRA_ARGS_ENV, LgtmDevServicesAutoConfiguration.TEMPO_MCP_SERVER_ARG);
        addArgument(LgtmDevServicesAutoConfiguration.PROMETHEUS_EXTRA_ARGS_ENV, LgtmDevServicesAutoConfiguration.PROMETHEUS_START_TIME_ARG);
    }

    private void addArgument(String variable, String argument) {
        String configuredArguments = getEnvMap().get(variable);
        if (!StringUtils.hasText(configuredArguments)) {
            withEnv(variable, argument);
        } else if (!List.of(configuredArguments.strip().split("\\s+")).contains(argument)) {
            withEnv(variable, argument + " " + configuredArguments.strip());
        }
    }

}
