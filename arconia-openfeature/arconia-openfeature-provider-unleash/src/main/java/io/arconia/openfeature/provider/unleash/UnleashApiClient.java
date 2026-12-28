package io.arconia.openfeature.provider.unleash;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import io.arconia.openfeature.provider.unleash.FetchResult.Failed;
import io.arconia.openfeature.provider.unleash.FetchResult.NotModified;
import io.arconia.openfeature.provider.unleash.FetchResult.Updated;

/**
 * Calls the client API of Unleash.
 */
final class UnleashApiClient {

    private static final Logger logger = LoggerFactory.getLogger(UnleashApiClient.class);

    /**
     * Tells Unleash how often the application sends the request, in milliseconds, as the
     * Unleash SDKs do.
     */
    private static final String INTERVAL_HEADER = "UNLEASH-INTERVAL";

    private final RestClient restClient;

    private final String fetchInterval;

    private final String metricsInterval;

    private final int maxResponseSize;

    /**
     * The URI of the feature flags, as a template, so that its observations, when enabled,
     * carry the path rather than nothing.
     */
    private final String featuresUri;

    private final Map<String, String> featuresUriVariables = new LinkedHashMap<>();

    UnleashApiClient(RestClient restClient, @Nullable String projectName, @Nullable String namePrefix, Duration fetchInterval, Duration metricsInterval,
            int maxResponseSize) {
        this.restClient = restClient;
        this.fetchInterval = String.valueOf(fetchInterval.toMillis());
        this.metricsInterval = String.valueOf(metricsInterval.toMillis());
        this.maxResponseSize = maxResponseSize;
        List<String> query = new ArrayList<>();
        if (projectName != null) {
            query.add("project={project}");
            featuresUriVariables.put("project", projectName);
        }
        if (namePrefix != null) {
            query.add("namePrefix={namePrefix}");
            featuresUriVariables.put("namePrefix", namePrefix);
        }
        this.featuresUri = query.isEmpty() ? "/client/features" : "/client/features?" + String.join("&", query);
    }

    /**
     * Fetches the feature flags, unless they haven't changed since the version the tag
     * identifies. It never throws: a failure is one of the possible results.
     */
    FetchResult fetchFeatures(@Nullable String etag) {
        try {
            return restClient.get()
                    .uri(featuresUri, featuresUriVariables)
                    .accept(MediaType.APPLICATION_JSON)
                    .header(INTERVAL_HEADER, fetchInterval)
                    .headers(headers -> {
                        if (etag != null) {
                            headers.setIfNoneMatch(etag);
                        }
                    })
                    .exchange((request, response) -> {
                        HttpStatusCode status = response.getStatusCode();
                        if (status.isSameCodeAs(HttpStatus.NOT_MODIFIED)) {
                            return new NotModified();
                        }
                        if (status.isSameCodeAs(HttpStatus.UNAUTHORIZED) || status.isSameCodeAs(HttpStatus.FORBIDDEN)) {
                            return new Failed("Unleash rejected the API token with HTTP status " + status.value(), status.value());
                        }
                        if (!status.is2xxSuccessful()) {
                            return new Failed("Unleash responded with HTTP status " + status.value(), status.value());
                        }
                        String features = read(response.getBody(), response.getHeaders().getContentLength());
                        if (features == null) {
                            return new Failed("Unleash returned more feature flags than the %d bytes the provider accepts".formatted(maxResponseSize),
                                    Failed.TOO_LARGE);
                        }
                        return new Updated(features, response.getHeaders().getFirst(HttpHeaders.ETAG));
                    });
        } catch (RuntimeException ex) {
            return new Failed(describe(ex), Failed.NO_STATUS);
        }
    }

    /**
     * Reads the feature flags, or nothing when they are larger than the provider accepts.
     * No more than that is ever read, whatever length Unleash announces.
     */
    @Nullable
    private String read(InputStream body, long contentLength) throws IOException {
        if (contentLength > maxResponseSize) {
            return null;
        }
        byte[] bytes = body.readNBytes(maxResponseSize + 1);
        return bytes.length > maxResponseSize ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    /**
     * Registers the application with Unleash. Returns whether Unleash accepted it.
     */
    boolean register(String registration) {
        return post("/client/register", registration);
    }

    /**
     * Sends how often each feature flag was evaluated. Returns whether Unleash accepted it.
     */
    boolean sendMetrics(String metrics) {
        return post("/client/metrics", metrics);
    }

    /**
     * Posts JSON to Unleash. It never throws: a failure is logged and reported as not accepted.
     */
    private boolean post(String path, String json) {
        try {
            HttpStatusCode status = restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(INTERVAL_HEADER, metricsInterval)
                    .body(json)
                    .exchange((request, response) -> response.getStatusCode());
            if (!status.is2xxSuccessful()) {
                logger.debug("Unleash answered the request to {} with HTTP status {}", path, status.value());
            }
            return status.is2xxSuccessful();
        } catch (RuntimeException ex) {
            logger.debug("The request to {} of Unleash failed: {}", path, describe(ex));
            return false;
        }
    }

    private static String describe(Throwable ex) {
        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
        String message = cause.getMessage();
        return message != null ? cause.getClass().getSimpleName() + ": " + message : cause.getClass().getSimpleName();
    }

}
