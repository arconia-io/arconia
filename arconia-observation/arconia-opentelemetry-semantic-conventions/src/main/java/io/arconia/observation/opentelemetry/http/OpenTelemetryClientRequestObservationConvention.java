package io.arconia.observation.opentelemetry.http;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.ErrorAttributes;
import io.opentelemetry.semconv.HttpAttributes;
import io.opentelemetry.semconv.HttpAttributes.HttpRequestMethodValues;
import io.opentelemetry.semconv.ServerAttributes;
import io.opentelemetry.semconv.UrlAttributes;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.observation.ClientHttpObservationDocumentation.LowCardinalityKeyNames;
import org.springframework.http.client.observation.ClientRequestObservationContext;
import org.springframework.http.client.observation.DefaultClientRequestObservationConvention;
import org.springframework.web.client.ResourceAccessException;


/**
 * Observation convention for HTTP client requests following the OpenTelemetry Semantic Conventions,
 * applied to {@code RestClient} and {@code RestTemplate}.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/http/http-spans/#http-client-span">HTTP Client Spans</a>
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/http/http-metrics/#metric-httpclientrequestduration">HTTP Client Metrics</a>
 */
public final class OpenTelemetryClientRequestObservationConvention extends DefaultClientRequestObservationConvention {

    /**
     * The name of the metric reporting the HTTP client requests.
     */
    public static final String METRIC_NAME = "http.client.request.duration";

    private static final String REDACTED_USER_INFO = UrlQuerySanitizer.REDACTED + ":" + UrlQuerySanitizer.REDACTED;

    /**
     * The methods the conventions define as known by default.
     */
    private static final Set<String> KNOWN_METHODS = Set.of(HttpRequestMethodValues.CONNECT, HttpRequestMethodValues.DELETE,
            HttpRequestMethodValues.GET, HttpRequestMethodValues.HEAD, HttpRequestMethodValues.OPTIONS,
            HttpRequestMethodValues.PATCH, HttpRequestMethodValues.POST, HttpRequestMethodValues.PUT,
            HttpRequestMethodValues.TRACE, "QUERY");

    /**
     * The parts of a URI template around its path: the scheme and the authority, then the query string and the fragment.
     */
    private static final Pattern AROUND_PATH = Pattern.compile("^https?://[^/?#]*|[?#].*$", Pattern.DOTALL);

    private final List<String> queryParametersToRedact;

    private final Map<String, String> requestHeaderAttributeKeys;

    private final Map<String, String> responseHeaderAttributeKeys;

    public OpenTelemetryClientRequestObservationConvention(OpenTelemetryHttpOptions options) {
        super(METRIC_NAME);
        this.queryParametersToRedact = options.queryParametersToRedact();
        this.requestHeaderAttributeKeys = options.requestHeaderAttributeKeys();
        this.responseHeaderAttributeKeys = options.responseHeaderAttributeKeys();
    }

    /**
     * Names the span after the request method, or {@code HTTP} when the method is not a known one.
     */
    @Override
    public @Nullable String getContextualName(ClientRequestObservationContext context) {
        if (context.getCarrier() == null) {
            return null;
        }
        String method = getMethodValue(context);
        return method != null ? method : "HTTP";
    }

    // LOW CARDINALITY

    @Override
    public KeyValues getLowCardinalityKeyValues(ClientRequestObservationContext context) {
        var keyValues = KeyValues.of(exception(context), outcome(context), uri(context));
        keyValues = method(keyValues, context);
        keyValues = statusCode(keyValues, context);
        keyValues = serverAddress(keyValues, context);
        keyValues = serverPort(keyValues, context);
        return keyValues;
    }

    @Override
    protected KeyValue exception(ClientRequestObservationContext context) {
        Integer status = getStatusCode(context);
        if (status != null && status >= 400) {
            return KeyValue.of(ErrorAttributes.ERROR_TYPE.getKey(), String.valueOf(status));
        }
        Throwable error = context.getError();
        if (error != null) {
            if (error instanceof ResourceAccessException && error.getCause() != null) {
                error = error.getCause();
            }
            return KeyValue.of(ErrorAttributes.ERROR_TYPE.getKey(), error.getClass().getName());
        }
        return KeyValue.of(ErrorAttributes.ERROR_TYPE.getKey(), KeyValue.NONE_VALUE);
    }

    /**
     * Records the path of the URI template. When an application calls a full URL without a template, the URL
     * is the template, so the query string is left out: it can hold credentials, such as the signature of a
     * presigned URL, and makes every value different.
     */
    @Override
    protected KeyValue uri(ClientRequestObservationContext context) {
        if (context.getUriTemplate() == null) {
            return super.uri(context);
        }
        String path = AROUND_PATH.matcher(context.getUriTemplate()).replaceAll("");
        return KeyValue.of(LowCardinalityKeyNames.URI, path.startsWith("/") ? path : "/" + path);
    }

    private KeyValues method(KeyValues keyValues, ClientRequestObservationContext context) {
        if (context.getCarrier() != null) {
            String method = getMethodValue(context);
            return keyValues.and(HttpAttributes.HTTP_REQUEST_METHOD.getKey(), method != null ? method : HttpRequestMethodValues.OTHER);
        }
        return keyValues;
    }

    private KeyValues statusCode(KeyValues keyValues, ClientRequestObservationContext context) {
        Integer status = getStatusCode(context);
        if (status != null) {
            return keyValues.and(HttpAttributes.HTTP_RESPONSE_STATUS_CODE.getKey(), String.valueOf(status));
        }
        return keyValues;
    }

    private KeyValues serverAddress(KeyValues keyValues, ClientRequestObservationContext context) {
        if (context.getCarrier() != null && context.getCarrier().getURI().getHost() != null) {
            return keyValues.and(ServerAttributes.SERVER_ADDRESS.getKey(), context.getCarrier().getURI().getHost());
        }
        return keyValues;
    }

    /**
     * Records the server port, falling back to the default port of the URL scheme when the URL doesn't specify one.
     * {@link URI} reports neither a host nor a port for host names it doesn't accept, such as the ones with an
     * underscore, so no port is recorded for them rather than the default one.
     */
    private KeyValues serverPort(KeyValues keyValues, ClientRequestObservationContext context) {
        if (context.getCarrier() != null && context.getCarrier().getURI().getHost() != null) {
            URI uri = context.getCarrier().getURI();
            int port = uri.getPort();
            if (port == -1) {
                port = switch (uri.getScheme() != null ? uri.getScheme() : "") {
                    case "http" -> 80;
                    case "https" -> 443;
                    default -> -1;
                };
            }
            if (port != -1) {
                return keyValues.and(ServerAttributes.SERVER_PORT.getKey(), Integer.toString(port));
            }
        }
        return keyValues;
    }

    // HIGH CARDINALITY

    @Override
    public KeyValues getHighCardinalityKeyValues(ClientRequestObservationContext context) {
        var keyValues = KeyValues.empty();
        keyValues = methodOriginal(keyValues, context);
        keyValues = urlFull(keyValues, context);
        if (context.getCarrier() != null) {
            keyValues = headers(keyValues, context.getCarrier().getHeaders(), requestHeaderAttributeKeys);
        }
        if (context.getResponse() != null) {
            keyValues = headers(keyValues, context.getResponse().getHeaders(), responseHeaderAttributeKeys);
        }
        return keyValues;
    }

    private static KeyValues headers(KeyValues keyValues, HttpHeaders headers, Map<String, String> headerAttributeKeys) {
        for (Map.Entry<String, String> header : headerAttributeKeys.entrySet()) {
            List<String> values = headers.get(header.getKey());
            if (values != null && !values.isEmpty()) {
                keyValues = keyValues.and(header.getValue(), String.join(",", values));
            }
        }
        return keyValues;
    }

    private KeyValues methodOriginal(KeyValues keyValues, ClientRequestObservationContext context) {
        if (context.getCarrier() != null && getMethodValue(context) == null) {
            return keyValues.and(HttpAttributes.HTTP_REQUEST_METHOD_ORIGINAL.getKey(), context.getCarrier().getMethod().name());
        }
        return keyValues;
    }

    private KeyValues urlFull(KeyValues keyValues, ClientRequestObservationContext context) {
        if (context.getCarrier() != null) {
            return keyValues.and(UrlAttributes.URL_FULL.getKey(), sanitizeUrl(context.getCarrier().getURI()));
        }
        return keyValues;
    }

    /**
     * Returns the URL with the credentials and the values of sensitive query parameters redacted, as the conventions require.
     * The credentials are everything before the last {@code @} of the authority, since {@link URI} doesn't report them
     * when it can't parse the authority, such as for a host name with an underscore.
     */
    private String sanitizeUrl(URI uri) {
        String url = uri.toASCIIString();
        boolean hasCredentials = uri.getRawAuthority() != null && uri.getRawAuthority().contains("@");
        if (!hasCredentials && uri.getRawQuery() == null) {
            return url;
        }
        URI asciiUri = URI.create(url);
        StringBuilder sanitized = new StringBuilder(url.length());
        if (asciiUri.getScheme() != null) {
            sanitized.append(asciiUri.getScheme()).append(':');
        }
        String authority = asciiUri.getRawAuthority();
        if (authority != null) {
            sanitized.append("//");
            if (hasCredentials) {
                sanitized.append(REDACTED_USER_INFO).append('@');
            }
            sanitized.append(authority, authority.lastIndexOf('@') + 1, authority.length());
        }
        if (asciiUri.getRawPath() != null) {
            sanitized.append(asciiUri.getRawPath());
        }
        if (asciiUri.getRawQuery() != null) {
            sanitized.append('?').append(UrlQuerySanitizer.sanitize(asciiUri.getRawQuery(), queryParametersToRedact));
        }
        if (asciiUri.getRawFragment() != null) {
            sanitized.append('#').append(asciiUri.getRawFragment());
        }
        return sanitized.toString();
    }

    @Nullable
    private String getMethodValue(ClientRequestObservationContext context) {
        if (context.getCarrier() != null) {
            String method = context.getCarrier().getMethod().name();
            if (KNOWN_METHODS.contains(method)) {
                return method;
            }
        }
        return null;
    }

    private static @Nullable Integer getStatusCode(ClientRequestObservationContext context) {
        ClientHttpResponse response = context.getResponse();
        if (response != null) {
            try {
                return response.getStatusCode().value();
            } catch (IOException ex) {
                // The status code is not available
            }
        }
        return null;
    }

}
