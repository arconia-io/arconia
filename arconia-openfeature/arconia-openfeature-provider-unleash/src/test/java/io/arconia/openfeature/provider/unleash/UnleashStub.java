package io.arconia.openfeature.provider.unleash;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * A stand-in for the client API of Unleash, which serves feature flags with an entity tag,
 * records the requests it receives, and can be told to fail.
 */
public final class UnleashStub implements AutoCloseable {

    public static final String FEATURES = """
            {
              "version": 2,
              "features": [
                { "name": "book-management", "project": "library", "type": "release", "enabled": true, "strategies": [ { "name": "default" } ] },
                { "name": "reporting", "enabled": false, "strategies": [ { "name": "default" } ] },
                { "name": "order-management", "enabled": true, "strategies": [
                    { "name": "default", "constraints": [ { "contextName": "tenantId", "operator": "IN", "values": [ "acme" ] } ] } ] },
                { "name": "beta", "enabled": true, "strategies": [ { "name": "userWithId", "parameters": { "userIds": "user-1" } } ] },
                { "name": "banner", "enabled": true, "strategies": [ { "name": "default" } ],
                  "variants": [ { "name": "blue", "weight": 1000, "payload": { "type": "string", "value": "Hello" } } ] },
                { "name": "page-size", "enabled": true, "strategies": [ { "name": "default" } ],
                  "variants": [ { "name": "large", "weight": 1000, "payload": { "type": "number", "value": "50" } } ] },
                { "name": "quota", "enabled": true, "strategies": [ { "name": "default" } ],
                  "variants": [ { "name": "huge", "weight": 1000, "payload": { "type": "number", "value": "9007199254740993" } } ] },
                { "name": "layout", "enabled": true, "strategies": [ { "name": "default" } ],
                  "variants": [ { "name": "wide", "weight": 1000, "payload": { "type": "json", "value": "{\\"columns\\": 3}" } } ] },
                { "name": "plain", "enabled": true, "strategies": [ { "name": "default" } ],
                  "variants": [ { "name": "simple", "weight": 1000 } ] },
                { "name": "no-variants", "enabled": true, "strategies": [ { "name": "default" } ] },
                { "name": "campaign", "enabled": true, "strategies": [
                    { "name": "default", "constraints": [ { "contextName": "currentTime", "operator": "DATE_AFTER", "value": "2027-01-01T00:00:00Z" } ] } ] }
              ]
            }
            """;

    private final HttpServer server;

    private final List<Request> requests = new CopyOnWriteArrayList<>();

    private final List<String> registrations = new CopyOnWriteArrayList<>();

    private final List<String> metrics = new CopyOnWriteArrayList<>();

    private final List<Request> usageRequests = new CopyOnWriteArrayList<>();

    private volatile int usageStatus = 202;

    private volatile String features = FEATURES;

    private volatile int status = 200;

    private volatile boolean lengthAnnounced = true;

    public UnleashStub() {
        try {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        server.createContext("/api/client/features", this::handle);
        server.createContext("/api/client/register", exchange -> record(exchange, registrations));
        server.createContext("/api/client/metrics", exchange -> record(exchange, metrics));
        server.start();
    }

    public String getApiUrl() {
        return "http://localhost:" + server.getAddress().getPort() + "/api";
    }

    public List<Request> getRequests() {
        return requests;
    }

    /**
     * Answers every request with the given status from now on. Anything but 200 has no body.
     */
    public void respondWith(int status) {
        this.status = status;
    }

    /**
     * Sends the feature flags without saying how long they are from now on.
     */
    public void respondWithoutLength() {
        this.lengthAnnounced = false;
    }

    /**
     * Bodies of the requests that registered an application.
     */
    public List<String> getRegistrations() {
        return registrations;
    }

    /**
     * Bodies of the requests that reported the usage of the feature flags.
     */
    public List<String> getMetrics() {
        return metrics;
    }

    /**
     * The requests that registered an application or reported the usage of the feature flags.
     */
    public List<Request> getUsageRequests() {
        return usageRequests;
    }

    /**
     * Answers every registration and usage request with the given status from now on.
     */
    public void respondToUsageWith(int status) {
        this.usageStatus = status;
    }

    public void changeFeatures(String features) {
        this.features = features;
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void record(HttpExchange exchange, List<String> bodies) throws IOException {
        try (exchange) {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            usageRequests.add(new Request(exchange.getRequestURI().getQuery(), Map.copyOf(exchange.getRequestHeaders()), null));
            if (usageStatus < 300) {
                bodies.add(body);
            }
            exchange.sendResponseHeaders(usageStatus, -1);
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String ifNoneMatch = exchange.getRequestHeaders().getFirst("If-None-Match");
            requests.add(new Request(exchange.getRequestURI().getQuery(), Map.copyOf(exchange.getRequestHeaders()), ifNoneMatch));
            if (status != 200) {
                exchange.sendResponseHeaders(status, -1);
                return;
            }
            String body = features;
            String etag = "\"" + Integer.toHexString(body.hashCode()) + "\"";
            if (etag.equals(ifNoneMatch)) {
                exchange.sendResponseHeaders(304, -1);
                return;
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.getResponseHeaders().add("ETag", etag);
            exchange.sendResponseHeaders(200, lengthAnnounced ? bytes.length : 0);
            exchange.getResponseBody().write(bytes);
        }
    }

    public record Request(String query, Map<String, List<String>> headers, String ifNoneMatch) {

        public String header(String name) {
            return headers.entrySet().stream()
                    .filter(entry -> entry.getKey().equalsIgnoreCase(name))
                    .map(entry -> entry.getValue().getFirst())
                    .findFirst()
                    .orElse(null);
        }

    }

}
