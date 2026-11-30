package io.arconia.dev.ui.modules.web.server;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import jakarta.servlet.ServletContext;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.web.server.Http2;
import org.springframework.boot.web.server.Ssl;
import org.springframework.boot.web.server.WebServer;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.context.WebApplicationContext;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;

/**
 * What the card of the Web Server module shows about how the application is reached: the
 * server, the protocol, the port it listens on, and the context path of the application. The
 * server and its port are not known in an application context without a server, as in some
 * tests.
 */
final class WebServerItems {

    private final WebApplicationContext applicationContext;

    private final ObjectProvider<ServerProperties> serverProperties;

    WebServerItems(WebApplicationContext applicationContext, ObjectProvider<ServerProperties> serverProperties) {
        this.applicationContext = applicationContext;
        this.serverProperties = serverProperties;
    }

    List<CardItem> items() {
        ServletContext servletContext = this.applicationContext.getServletContext();
        String contextPath = (servletContext != null) ? servletContext.getContextPath() : "";
        List<CardItem> items = new ArrayList<>();
        Server server = server();
        if (server != null) {
            items.add(InfoItem.of("Server", server.name()));
        }
        ServerProperties properties = this.serverProperties.getIfUnique();
        if (properties != null) {
            items.add(InfoItem.builder().label("Protocol").values(protocols(properties)).build());
        }
        WebServer webServer = (this.applicationContext instanceof WebServerApplicationContext context) ? context.getWebServer() : null;
        if (webServer != null && webServer.getPort() > 0) {
            items.add(InfoItem.of("Port", String.valueOf(webServer.getPort())));
        }
        items.add(InfoItem.code("Context path", contextPath.isEmpty() ? "/" : contextPath));
        return items;
    }

    /**
     * The server of the application, if it identifies itself.
     */
    @Nullable Server server() {
        return Server.of(this.applicationContext.getServletContext(), this.applicationContext.getClassLoader());
    }

    /**
     * The protocol a client uses with the server, as the application configures it: HTTPS when
     * SSL is on, which changes every address of the application, and HTTP/2 when that is on
     * too.
     */
    private static List<String> protocols(ServerProperties serverProperties) {
        List<String> protocols = new ArrayList<>();
        protocols.add(Ssl.isEnabled(serverProperties.getSsl()) ? "HTTPS" : "HTTP");
        Http2 http2 = serverProperties.getHttp2();
        if (http2.isEnabled()) {
            protocols.add("HTTP/2");
        }
        return protocols;
    }

    /**
     * The server of the application: its name and, for a server this module knows, one of its
     * classes, used to read its version. The version is then listed with the versions of the
     * card and not next to the name, as for any other module. A server this module doesn't know
     * is shown under the name it reports, which often includes its version.
     */
    record Server(String name, @Nullable Class<?> type) {

        /**
         * The servers this module knows, by the name they report, in lowercase.
         */
        private static final Map<String, Known> KNOWN = Map.of(
                "apache tomcat", new Known("Apache Tomcat", "org.apache.catalina.startup.Tomcat"),
                "jetty", new Known("Jetty", "org.eclipse.jetty.server.Server"));

        static @Nullable Server of(@Nullable ServletContext servletContext, @Nullable ClassLoader classLoader) {
            String info = (servletContext != null) ? servletContext.getServerInfo() : null;
            if (!StringUtils.hasText(info)) {
                return null;
            }
            Known known = KNOWN.get(info.split("/", 2)[0].strip().toLowerCase(Locale.ROOT));
            if (known != null && ClassUtils.isPresent(known.type(), classLoader)) {
                return new Server(known.name(), ClassUtils.resolveClassName(known.type(), classLoader));
            }
            return new Server(info, null);
        }

        /**
         * A server this module knows.
         *
         * @param name its display name on the card
         * @param type the name of one of its classes, used to read its version
         */
        private record Known(String name, String type) {
        }

    }

}
