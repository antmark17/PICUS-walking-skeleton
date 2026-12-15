package it.picus.geocoding.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Talks to a local in-process HTTP server: real HTTP code path, zero Geoapify credits. */
class JdkGeoapifyTransportTest {
    HttpServer server;
    final AtomicReference<String> seenQuery = new AtomicReference<>();
    volatile int status = 200;
    volatile long delayMs = 0;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/geocode/search", ex -> {
            seenQuery.set(ex.getRequestURI().getRawQuery());
            try { Thread.sleep(delayMs); } catch (InterruptedException ignored) { }
            byte[] body = "{\"results\":[]}".getBytes(StandardCharsets.UTF_8);
            try {
                ex.sendResponseHeaders(status, body.length);
                ex.getResponseBody().write(body);
            } catch (java.io.IOException ignored) { } finally { ex.close(); }
        });
        server.start();
    }

    @AfterEach void stop() { server.stop(0); }

    private JdkGeoapifyTransport transport(String key, long readMs) {
        return new JdkGeoapifyTransport("http://127.0.0.1:" + server.getAddress().getPort(), key, 1000, readMs);
    }

    @Test
    void sendsEncodedParametersAndKeyAsQueryAndReturnsStatusAndBody() throws Exception {
        Map<String, String> p = new LinkedHashMap<>();
        p.put("street", "Via dell'Università");
        p.put("city", "Sant'Agata de' Goti");
        var res = transport("secret-key", 2000).search(p);
        assertThat(res.status()).isEqualTo(200);
        assertThat(res.body()).contains("results");
        assertThat(seenQuery.get()).contains("street=Via+dell%27Universit%C3%A0").contains("apiKey=secret-key");
    }

    @Test
    void passesThroughErrorStatuses() throws Exception {
        status = 429;
        assertThat(transport("k", 2000).search(Map.of("street", "x")).status()).isEqualTo(429);
    }

    @Test
    void slowServerBecomesTimeoutWithoutLeakingTheKey() {
        delayMs = 1500;
        assertThatThrownBy(() -> transport("secret-key", 200).search(Map.of("street", "x")))
                .isInstanceOf(GeoapifyTransport.TransportTimeoutException.class)
                .hasMessageNotContaining("secret-key");
    }

    @Test
    void unreachableServerBecomesIoErrorWithoutLeakingTheKey() {
        var t = new JdkGeoapifyTransport("http://127.0.0.1:1", "secret-key", 500, 500);
        assertThatThrownBy(() -> t.search(Map.of("street", "x")))
                .isInstanceOf(GeoapifyTransport.TransportIoException.class)
                .hasMessageNotContaining("secret-key");
        assertThat(t.toString()).doesNotContain("secret-key");
    }
}
