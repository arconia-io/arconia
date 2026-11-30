package io.arconia.dev.ui.modules.web.server;

import jakarta.servlet.ServletContext;

import org.apache.catalina.startup.Tomcat;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.FilteredClassLoader;

import io.arconia.dev.ui.modules.web.server.WebServerItems.Server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link WebServerItems}.
 */
class WebServerItemsTests {

    private final ClassLoader classLoader = getClass().getClassLoader();

    @Test
    void knownServerIsShownUnderItsNameWithAClassToReadItsVersionFrom() {
        assertThat(Server.of(servletContext("Apache Tomcat/11.0.0"), this.classLoader)).isEqualTo(new Server("Apache Tomcat", Tomcat.class));
    }

    /**
     * Without the classes of the server, its version can't be read, so the server is shown as
     * it reports itself, version included.
     */
    @Test
    void knownServerWhoseClassesAreMissingIsShownAsItReportsItself() {
        ClassLoader withoutTomcat = new FilteredClassLoader("org.apache.catalina");

        assertThat(Server.of(servletContext("Apache Tomcat/11.0.0"), withoutTomcat)).isEqualTo(new Server("Apache Tomcat/11.0.0", null));
    }

    @Test
    void unknownServerIsShownAsItReportsItself() {
        assertThat(Server.of(servletContext("Undertow - 2.3.0"), this.classLoader)).isEqualTo(new Server("Undertow - 2.3.0", null));
    }

    @Test
    void serverIsNotKnownWithoutAServletContextOrWhenItDoesNotReportItself() {
        assertThat(Server.of(null, this.classLoader)).isNull();
        assertThat(Server.of(servletContext(" "), this.classLoader)).isNull();
    }

    private static ServletContext servletContext(String serverInfo) {
        ServletContext servletContext = mock(ServletContext.class);
        given(servletContext.getServerInfo()).willReturn(serverInfo);
        return servletContext;
    }

}
