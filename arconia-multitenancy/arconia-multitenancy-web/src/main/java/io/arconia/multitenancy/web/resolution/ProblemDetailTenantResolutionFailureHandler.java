package io.arconia.multitenancy.web.resolution;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.json.ProblemDetailJacksonMixin;
import org.springframework.util.Assert;

import tools.jackson.databind.json.JsonMapper;

import io.arconia.core.annotations.Incubating;
import io.arconia.multitenancy.web.resolution.TenantResolutionFailure.Outcome;

/**
 * Default {@link TenantResolutionFailureHandler} that writes an RFC 9457
 * {@link ProblemDetail} response. By default, a missing, invalid, or rejected tenant is
 * the caller's fault and gets a {@code 400 Bad Request}; a registry outage is not, and
 * gets a {@code 503 Service Unavailable}. The status of each outcome can be changed
 * with the {@link #builder() builder}.
 * <p>
 * The body is serialized with a dedicated {@link JsonMapper} carrying the same
 * {@link ProblemDetailJacksonMixin} Spring MVC applies, so that it has the shape of a
 * problem detail rendered by a controller while a customised application mapper cannot
 * break the error path.
 */
@Incubating
public final class ProblemDetailTenantResolutionFailureHandler implements TenantResolutionFailureHandler {

    private final JsonMapper jsonMapper = JsonMapper.builder()
        .addMixIn(ProblemDetail.class, ProblemDetailJacksonMixin.class)
        .build();

    private final Map<Outcome, HttpStatusCode> statuses;

    private ProblemDetailTenantResolutionFailureHandler(Map<Outcome, HttpStatusCode> statuses) {
        this.statuses = new EnumMap<>(statuses);
    }

    private static Map<Outcome, HttpStatusCode> defaultStatuses() {
        var statuses = new EnumMap<Outcome, HttpStatusCode>(Outcome.class);
        statuses.put(Outcome.MISSING, HttpStatus.BAD_REQUEST);
        statuses.put(Outcome.INVALID, HttpStatus.BAD_REQUEST);
        statuses.put(Outcome.REJECTED, HttpStatus.BAD_REQUEST);
        statuses.put(Outcome.UNAVAILABLE, HttpStatus.SERVICE_UNAVAILABLE);
        return statuses;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, TenantResolutionFailure failure) throws IOException {
        Assert.notNull(request, "request cannot be null");
        Assert.notNull(response, "response cannot be null");
        Assert.notNull(failure, "failure cannot be null");
        var status = statuses.get(failure.outcome());
        Assert.state(status != null, () -> "No status for outcome " + failure.outcome());
        var problemDetail = ProblemDetail.forStatusAndDetail(status, failure.message());
        problemDetail.setInstance(instanceFor(request));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setStatus(status.value());
        response.getWriter().write(jsonMapper.writeValueAsString(problemDetail));
    }

    /**
     * The request URI is client input, so a value that is not a valid URI leaves the
     * instance unset rather than failing the error response.
     */
    @Nullable
    private static URI instanceFor(HttpServletRequest request) {
        try {
            return URI.create(request.getRequestURI());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Creates a new builder for {@link ProblemDetailTenantResolutionFailureHandler}.
     */
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private final Map<Outcome, HttpStatusCode> statuses = defaultStatuses();

        private Builder() {}

        /**
         * Status of the response for the given outcome, replacing the default one.
         */
        public Builder status(Outcome outcome, HttpStatusCode status) {
            Assert.notNull(outcome, "outcome cannot be null");
            Assert.notNull(status, "status cannot be null");
            statuses.put(outcome, status);
            return this;
        }

        /**
         * Builds the {@link ProblemDetailTenantResolutionFailureHandler} instance.
         */
        public ProblemDetailTenantResolutionFailureHandler build() {
            return new ProblemDetailTenantResolutionFailureHandler(statuses);
        }

    }

}
