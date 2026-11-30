package io.arconia.dev.ui.server.web;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Enumeration;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletRequestWrapper;
import jakarta.servlet.http.HttpServletRequest;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Internal;

/**
 * Decides which requests the Dev UI accepts: only those of the developer, on the machine the
 * application runs on.
 * <p>
 * A request must be addressed to the local machine, by one of its own names. This stops a web
 * page from reaching the Dev UI through a host name that it controls and that resolves to the
 * local machine (DNS rebinding). The host is checked twice: as the web server reports it and
 * as the {@code Host} header states it. An application that trusts forwarded headers reports
 * the host from those headers, and a web page can set them on its own requests.
 * <p>
 * A request must also come from the local machine. This is read from the connection: both
 * ends must be addresses of the local machine itself. A web server listens on every network
 * interface by default, so without this check any machine on the same network could reach
 * the Dev UI by using a name of the local machine in its request.
 * <p>
 * It must also come directly from the local machine. A request with a forwarded header was
 * passed on by something, such as a proxy or a tunnel that exposes the application to the
 * internet. When that runs on the local machine, the connection comes from the local machine
 * no matter who sent the request.
 * <p>
 * A page of another website that is open in the developer's browser can still send a request
 * to the Dev UI on the local machine. So a request sent by a page must come from a page of
 * the Dev UI itself. The browser puts the origin of the sending page in the {@code Origin}
 * header whenever that page could read the response or change something, and the Dev UI
 * rejects every origin except its own: same scheme, host, and port. A page of another
 * application on the local machine has a different port, and therefore a different origin.
 * Relying on the browser to withhold the response is not enough. The application can allow
 * pages of other origins to read its responses with a CORS filter that runs before the Dev
 * UI, and that permission would cover the Dev UI too. A request without the header is
 * accepted: the browser doesn't send it when it opens the Dev UI from a link, or with the
 * read-only requests of the Dev UI, and a tool such as curl already runs on the local
 * machine.
 * <p>
 * A mutating request must also carry a Dev UI header. A page can only add its own header to
 * a request that it sends from a script, and the browser includes the origin of such a
 * request. So the header also covers browsers that don't send the origin with every request
 * that changes something.
 */
@Internal
public final class DevUiAccess {

    /**
     * The header that a mutating request must carry.
     */
    public static final String WRITE_HEADER = "Arconia-Dev-UI";

    /**
     * The value a rejection uses for a client whose address is unknown.
     */
    static final String UNKNOWN_CLIENT = "unknown";

    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "::1");

    private static final String FORWARDED_HEADER = "forwarded";

    private static final String FORWARDED_HEADER_PREFIX = "x-forwarded-";

    private static final Pattern IP_ADDRESS = Pattern.compile("\\d{1,3}(?:\\.\\d{1,3}){3}|[0-9a-fA-F.]*+:[0-9a-fA-F:.]*+");

    /**
     * Whether the given request is accepted.
     */
    public boolean accepts(HttpServletRequest request) {
        return rejection(request) == null;
    }

    /**
     * Returns why the given request is rejected, or {@code null} when it is accepted.
     * <p>
     * Where the request comes from is read from the connection, beneath any wrapper that a
     * filter added. When an application trusts forwarded headers, the client address of a
     * request is replaced with the address a header claims, and anyone can set that to an
     * address of the local machine. When a Spring filter does this, the real address is still
     * available beneath its wrapper. When the web server does it, the real address is lost.
     * But no web server replaces the address the connection arrived at, and a connection from
     * another machine never arrives at an address of the local machine itself.
     */
    @Nullable
    Rejection rejection(HttpServletRequest request) {
        String host = request.getServerName();
        if (host == null || !isLocal(host)) {
            return new Rejection(Rejection.Kind.HOST, String.valueOf(host));
        }
        String hostHeader = request.getHeader(HttpHeaders.HOST);
        if (hostHeader != null && !isLocal(withoutPort(hostHeader))) {
            return new Rejection(Rejection.Kind.HOST, hostHeader);
        }
        ServletRequest connection = connection(request);
        String client = connection.getRemoteAddr();
        if (!isLoopback(client)) {
            return new Rejection(Rejection.Kind.CLIENT, String.valueOf(client));
        }
        if (!isLoopback(connection.getLocalAddr())) {
            // The client address comes from a forwarded header, so it can't be trusted.
            return new Rejection(Rejection.Kind.CLIENT, UNKNOWN_CLIENT);
        }
        String forwardedHeader = forwardedHeader(connection);
        if (forwardedHeader != null) {
            return new Rejection(Rejection.Kind.FORWARDED, forwardedHeader);
        }
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && !isOwnOrigin(origin, connection)) {
            return new Rejection(Rejection.Kind.ORIGIN, origin);
        }
        return null;
    }

    @Nullable
    Rejection writeRejection(HttpServletRequest request) {
        if (request.getHeader(WRITE_HEADER) == null) {
            return new Rejection(Rejection.Kind.WRITE, request.getMethod());
        }
        return null;
    }

    /**
     * Returns the name of a header that shows the request was forwarded, if there is one:
     * {@code Forwarded} or one of the {@code X-Forwarded-*} headers. The headers are read
     * from the original request, because a Spring filter that applies them also hides them.
     */
    private static @Nullable String forwardedHeader(ServletRequest connection) {
        if (!(connection instanceof HttpServletRequest httpConnection)) {
            return null;
        }
        Enumeration<String> names = httpConnection.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            String lowerCaseName = name.toLowerCase(Locale.ROOT);
            if (lowerCaseName.equals(FORWARDED_HEADER) || lowerCaseName.startsWith(FORWARDED_HEADER_PREFIX)) {
                return name;
            }
        }
        return null;
    }

    /**
     * The request as the web server created it, beneath any wrapper that a filter added.
     */
    private static ServletRequest connection(HttpServletRequest request) {
        ServletRequest connection = request;
        while (connection instanceof ServletRequestWrapper wrapper) {
            connection = wrapper.getRequest();
        }
        return connection;
    }

    /**
     * Whether an {@code Origin} header matches the origin the request is addressed to: same
     * scheme, host, and port. Those are read from the request as the web server created it,
     * which takes them from the {@code Host} header that the browser sent. An origin consists
     * of a scheme, a host, and optionally a port, and nothing else. A page without an origin,
     * such as one in a sandboxed frame, sends {@code null}, which never matches the Dev UI.
     */
    private static boolean isOwnOrigin(String origin, ServletRequest connection) {
        URI uri;
        try {
            uri = new URI(origin.trim());
        } catch (URISyntaxException ex) {
            return false;
        }
        if (uri.getScheme() == null || uri.getHost() == null || uri.getRawUserInfo() != null
                || StringUtils.hasLength(uri.getRawPath()) || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            return false;
        }
        String scheme = connection.getScheme();
        return uri.getScheme().equalsIgnoreCase(scheme)
                && normalize(uri.getHost()).equals(normalize(connection.getServerName()))
                && effectivePort(uri.getPort(), uri.getScheme()) == effectivePort(connection.getServerPort(), scheme);
    }

    /**
     * The port of an origin. An origin omits the port when it is the default for its scheme.
     */
    private static int effectivePort(int port, String scheme) {
        if (port >= 0) {
            return port;
        }
        return "https".equalsIgnoreCase(scheme) ? 443 : 80;
    }

    private static boolean isLocal(String host) {
        return LOCAL_HOSTS.contains(normalize(host));
    }

    /**
     * Whether an address is a loopback address of the local machine. Only IP addresses are
     * accepted, so that no name is ever resolved. Some web servers report an IPv6 address in
     * brackets.
     */
    private static boolean isLoopback(@Nullable String address) {
        if (address == null) {
            return false;
        }
        String ipAddress = normalize(address);
        if (!IP_ADDRESS.matcher(ipAddress).matches()) {
            return false;
        }
        try {
            return InetAddress.getByName(ipAddress).isLoopbackAddress();
        } catch (UnknownHostException ex) {
            return false;
        }
    }

    /**
     * The host part of a {@code Host} header value, which may end with a port.
     */
    private static String withoutPort(String hostHeader) {
        String host = hostHeader.trim();
        if (host.startsWith("[")) {
            int end = host.indexOf(']');
            return (end > 0) ? host.substring(0, end + 1) : host;
        }
        int port = host.lastIndexOf(':');
        return (port > 0) ? host.substring(0, port) : host;
    }

    /**
     * Host names are compared in lowercase, and IPv6 addresses without their brackets.
     */
    private static String normalize(String host) {
        String normalizedHost = host.trim().toLowerCase(Locale.ROOT);
        if (normalizedHost.startsWith("[") && normalizedHost.endsWith("]")) {
            return normalizedHost.substring(1, normalizedHost.length() - 1);
        }
        return normalizedHost;
    }

    record Rejection(Kind kind, String value) {

        enum Kind {

            HOST, CLIENT, FORWARDED, ORIGIN, WRITE

        }

        private static final int MAX_VALUE_LENGTH = 100;

        /**
         * The value comes from the request, so it is made safe to log. Control characters are
         * replaced, so that it can't add lines to the log, and it is truncated, so that it
         * can't flood the log.
         */
        Rejection {
            StringBuilder safeValue = new StringBuilder(Math.min(value.length(), MAX_VALUE_LENGTH) + 1);
            value.codePoints().limit(MAX_VALUE_LENGTH)
                    .forEach(c -> safeValue.appendCodePoint(Character.isISOControl(c) ? '�' : c));
            if (value.codePointCount(0, value.length()) > MAX_VALUE_LENGTH) {
                safeValue.append('…');
            }
            value = safeValue.toString();
        }

        /**
         * The message written to the application log for the rejection.
         */
        String message() {
            return switch (this.kind) {
                case HOST -> "the host '%s' is not the local machine. The Dev UI only accepts requests addressed to 'localhost', '127.0.0.1' or '::1'."
                        .formatted(this.value);
                case CLIENT -> "the client '%s' is another machine. The Dev UI only accepts requests that come from the local machine."
                        .formatted(this.value);
                case FORWARDED -> "the request carries the '%s' header, so it was passed on by a proxy or a tunnel on the local machine, "
                        .formatted(this.value) + "and whoever sent it cannot be told to be on the local machine. "
                        + "The Dev UI only accepts requests that come straight from the local machine.";
                case ORIGIN -> "the request was sent by a page of '%s', another origin. The Dev UI only accepts requests sent by its own pages."
                        .formatted(this.value);
                case WRITE -> "a %s request changes something, and is only accepted from the Dev UI itself, with the '%s' header."
                        .formatted(this.value, WRITE_HEADER);
            };
        }

    }

}
