package io.arconia.dev.ui.server.web;

import java.util.Collections;
import java.util.Enumeration;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiAccess}.
 */
class DevUiAccessTests {

    private final DevUiAccess access = new DevUiAccess();

    @ParameterizedTest
    @ValueSource(strings = { "localhost", "LOCALHOST", "127.0.0.1", "::1", "[::1]" })
    void requestIsAcceptedWhenHostIsTheLocalMachine(String host) {
        assertThat(this.access.accepts(request(host))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "evil.example.com", "localhost.evil.example.com", "192.168.1.10", "dev.example.com" })
    void requestIsRejectedWhenHostIsNotTheLocalMachine(String host) {
        DevUiAccess.Rejection rejection = this.access.rejection(request(host));

        assertThat(rejection).isNotNull();
        assertThat(rejection).isEqualTo(new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.HOST, host));
        assertThat(rejection.message()).isEqualTo("the host '%s' is not the local machine. ".formatted(host)
                + "The Dev UI only accepts requests addressed to 'localhost', '127.0.0.1' or '::1'.");
    }

    @Test
    void requestWithoutHostIsRejected() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/a/dev/");
        request.setServerName(null);

        assertThat(this.access.rejection(request)).isEqualTo(new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.HOST, "null"));
    }

    @Test
    void requestWithoutOriginIsAccepted() {
        assertThat(this.access.accepts(request("localhost", 8080))).isTrue();
    }

    @ParameterizedTest
    @CsvSource({ "localhost, 8080, http://localhost:8080", "localhost, 8080, HTTP://LocalHost:8080", "localhost, 80, http://localhost",
            "127.0.0.1, 8080, http://127.0.0.1:8080", "[::1], 8080, http://[::1]:8080", "::1, 8080, http://[::1]:8080" })
    void requestSentByAPageOfTheDevUiIsAccepted(String host, int port, String origin) {
        MockHttpServletRequest request = request(host, port);
        request.addHeader(HttpHeaders.ORIGIN, origin);

        assertThat(this.access.accepts(request)).isTrue();
    }

    @Test
    void requestSentByAPageOfTheDevUiOverHttpsIsAccepted() {
        MockHttpServletRequest request = request("localhost", 443);
        request.setScheme("https");
        request.addHeader(HttpHeaders.ORIGIN, "https://localhost");

        assertThat(this.access.accepts(request)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://evil.example.com", "http://localhost:3000", "https://localhost:8080", "http://127.0.0.1:8080",
            "http://localhost", "null", "http://localhost:8080/a/dev", "http://user@localhost:8080", "not an origin" })
    void requestSentByAPageOfAnotherOriginIsRejected(String origin) {
        MockHttpServletRequest request = request("localhost", 8080);
        request.addHeader(HttpHeaders.ORIGIN, origin);

        DevUiAccess.Rejection rejection = this.access.rejection(request);

        assertThat(rejection).isNotNull();
        assertThat(rejection).isEqualTo(new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.ORIGIN, origin));
        assertThat(rejection.message()).isEqualTo("the request was sent by a page of '%s', another origin. ".formatted(origin)
                + "The Dev UI only accepts requests sent by its own pages.");
    }

    @Test
    void originIsComparedWithTheRequestAsTheWebServerMadeIt() {
        MockHttpServletRequest connection = request("localhost", 8080);
        connection.addHeader(HttpHeaders.ORIGIN, "https://localhost");
        HttpServletRequestWrapper forwarded = new HttpServletRequestWrapper(connection) {

            @Override
            public String getScheme() {
                return "https";
            }

            @Override
            public int getServerPort() {
                return 443;
            }

        };

        assertThat(this.access.rejection(forwarded)).isEqualTo(new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.ORIGIN, "https://localhost"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "localhost", "localhost:8080", "LocalHost:9090", "127.0.0.1:8080", "[::1]", "[::1]:8080" })
    void requestIsAcceptedWhenHostHeaderIsTheLocalMachine(String hostHeader) {
        MockHttpServletRequest request = request("localhost");
        request.addHeader(HttpHeaders.HOST, hostHeader);

        assertThat(this.access.accepts(request)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "evil.example.com", "evil.example.com:8080", "localhost.evil.example.com:8080", "[2001:db8::1]:8080", "" })
    void requestIsRejectedWhenHostHeaderIsNotTheLocalMachineWhateverTheServerReports(String hostHeader) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.HOST, hostHeader);
        HttpServletRequest forwardedRequest = new HttpServletRequestWrapper(request) {
            @Override
            public String getServerName() {
                return "localhost";
            }
        };

        assertThat(this.access.rejection(forwardedRequest)).isEqualTo(new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.HOST, hostHeader));
    }

    @ParameterizedTest
    @ValueSource(strings = { "127.0.0.1", "127.0.0.5", "::1", "0:0:0:0:0:0:0:1", "::ffff:127.0.0.1" })
    void requestAddressedToTheLocalMachineIsAcceptedWhenItComesFromIt(String remoteAddress) {
        MockHttpServletRequest request = request("localhost");
        request.setRemoteAddr(remoteAddress);

        assertThat(this.access.accepts(request)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "192.168.1.20", "10.0.0.7", "172.17.0.1", "2001:db8::1", "not an address" })
    void requestAddressedToTheLocalMachineIsRejectedWhenItComesFromAnotherMachine(String remoteAddress) {
        MockHttpServletRequest request = request("localhost");
        request.setRemoteAddr(remoteAddress);

        DevUiAccess.Rejection rejection = this.access.rejection(request);

        assertThat(rejection).isNotNull();
        assertThat(rejection).isEqualTo(new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.CLIENT, remoteAddress));
        assertThat(rejection.message())
                .isEqualTo("the client '%s' is another machine. The Dev UI only accepts requests that come from the local machine.".formatted(remoteAddress));
    }

    @Test
    void addressThatFilterClaimsForTheRequestDoesNotCount() {
        MockHttpServletRequest connection = request("localhost");
        connection.setRemoteAddr("192.168.1.20");
        HttpServletRequestWrapper forwarded = new HttpServletRequestWrapper(connection) {

            @Override
            public String getRemoteAddr() {
                return "127.0.0.1";
            }

        };

        assertThat(this.access.accepts(forwarded)).isFalse();
        assertThat(this.access.rejection(forwarded).value()).isEqualTo("192.168.1.20");
    }

    @ParameterizedTest
    @ValueSource(strings = { "Forwarded", "X-Forwarded-For", "x-forwarded-host", "X-Forwarded-Proto" })
    void requestPassedOnByAProxyOnTheLocalMachineIsNotOneOfTheLocalMachine(String header) {
        MockHttpServletRequest request = request("localhost");
        request.setRemoteAddr("127.0.0.1");
        request.addHeader(header, "203.0.113.7");

        DevUiAccess.Rejection rejection = this.access.rejection(request);

        assertThat(rejection).isNotNull();
        assertThat(rejection).isEqualTo(new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.FORWARDED, header));
        assertThat(rejection.message()).contains("'%s' header".formatted(header))
                .contains("The Dev UI only accepts requests that come straight from the local machine.");
    }

    @Test
    void forwardedHeaderThatAFilterHidesStillCounts() {
        MockHttpServletRequest connection = request("localhost");
        connection.setRemoteAddr("127.0.0.1");
        connection.addHeader("X-Forwarded-For", "203.0.113.7");
        HttpServletRequestWrapper withoutForwardedHeaders = new HttpServletRequestWrapper(connection) {

            @Override
            public Enumeration<String> getHeaderNames() {
                return Collections.emptyEnumeration();
            }

        };

        assertThat(this.access.accepts(withoutForwardedHeaders)).isFalse();
    }

    @Test
    void otherHeadersSayNothingAboutWhereARequestComesFrom() {
        MockHttpServletRequest request = request("localhost");
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("X-Request-Id", "42");
        request.addHeader("Accept", "application/json");

        assertThat(this.access.accepts(request)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "192.168.1.10", "10.0.0.3", "172.17.0.2", "2001:db8::2" })
    void requestThatArrivedFromTheNetworkIsRejectedWhateverAddressItClaimsToComeFrom(String localAddress) {
        MockHttpServletRequest request = request("localhost");
        request.setRemoteAddr("127.0.0.1");
        request.setLocalAddr(localAddress);

        DevUiAccess.Rejection rejection = this.access.rejection(request);

        assertThat(rejection).isEqualTo(new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.CLIENT, "unknown"));
    }

    @Test
    void requestThatArrivedFromTheNetworkWithForwardedHeaderIsRejectedForItsClient() {
        MockHttpServletRequest request = request("localhost");
        request.setRemoteAddr("127.0.0.1");
        request.setLocalAddr("192.168.1.10");
        request.addHeader("X-Forwarded-For", "127.0.0.1");

        assertThat(this.access.rejection(request)).isEqualTo(new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.CLIENT, "unknown"));
    }

    @Test
    void addressThatFilterClaimsTheRequestArrivedAtDoesNotCount() {
        MockHttpServletRequest connection = request("localhost");
        connection.setRemoteAddr("127.0.0.1");
        connection.setLocalAddr("192.168.1.10");
        HttpServletRequestWrapper forwarded = new HttpServletRequestWrapper(connection) {

            @Override
            public String getLocalAddr() {
                return "127.0.0.1";
            }

        };

        assertThat(this.access.accepts(forwarded)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "[0:0:0:0:0:0:0:1]", "[::1]" })
    void addressOfTheLocalMachineCanBeInBrackets(String address) {
        MockHttpServletRequest request = request("localhost");
        request.setRemoteAddr(address);
        request.setLocalAddr(address);

        assertThat(this.access.accepts(request)).isTrue();
    }

    @Test
    void rejectionCannotAddLinesToTheLog() {
        DevUiAccess.Rejection rejection = new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.HOST, "evil.example.com\r\nINFO Forged line\u001b[31m");

        assertThat(rejection.value()).isEqualTo("evil.example.com��INFO Forged line�[31m");
        assertThat(rejection.message()).doesNotContain("\r", "\n", "\u001b");
    }

    @Test
    void rejectionCannotFloodTheLog() {
        DevUiAccess.Rejection rejection = new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.HOST, "a".repeat(10_000));

        assertThat(rejection.value()).isEqualTo("a".repeat(100) + "…");
    }

    @Test
    void mutatingRequestIsAcceptedWithTheHeaderOfTheDevUi() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/a/dev/api/actions/restart");
        request.addHeader("Arconia-Dev-UI", "1");

        assertThat(this.access.writeRejection(request)).isNull();
    }

    @Test
    void mutatingRequestIsRejectedWithoutTheHeaderOfTheDevUi() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/a/dev/api/actions/restart");
        request.addHeader(HttpHeaders.ORIGIN, "http://localhost:8080");

        assertThat(this.access.writeRejection(request))
                .isEqualTo(new DevUiAccess.Rejection(DevUiAccess.Rejection.Kind.WRITE, "POST"));
    }

    private static MockHttpServletRequest request(String host) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/a/dev");
        request.setServerName(host);
        return request;
    }

    private static MockHttpServletRequest request(String host, int port) {
        MockHttpServletRequest request = request(host);
        request.setServerPort(port);
        return request;
    }

}
