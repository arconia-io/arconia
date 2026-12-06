package io.arconia.dev.services.ollama;

import java.io.IOException;
import java.net.InetSocketAddress;

import com.sun.net.httpserver.HttpServer;

/**
 * An HTTP server answering like an Ollama service that has every model, standing in for a
 * native Ollama service in tests.
 */
final class FakeOllamaService implements AutoCloseable {

    private final HttpServer server;

    private FakeOllamaService(int status) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
    }

    /**
     * A service answering every request with 200, as Ollama does for its root URL and for a
     * model it has.
     */
    static FakeOllamaService start() throws IOException {
        return new FakeOllamaService(200);
    }

    /**
     * A service answering every request with the given status.
     */
    static FakeOllamaService answering(int status) throws IOException {
        return new FakeOllamaService(status);
    }

    String baseUrl() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
    }

}
