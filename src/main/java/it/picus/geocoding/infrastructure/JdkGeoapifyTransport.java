package it.picus.geocoding.infrastructure;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** java.net.http implementation. The API key travels only in the query string and is never logged or stored. */
@Component
public class JdkGeoapifyTransport implements GeoapifyTransport {

    private final HttpClient client;
    private final String baseUrl;
    private final String apiKey;
    private final Duration readTimeout;

    public JdkGeoapifyTransport(
            @Value("${picus.geocoding.geoapify.base-url:https://api.geoapify.com}") String baseUrl,
            @Value("${picus.geocoding.geoapify.api-key:}") String apiKey,
            @Value("${picus.geocoding.geoapify.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${picus.geocoding.geoapify.read-timeout-ms:5000}") long readTimeoutMs) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.readTimeout = Duration.ofMillis(readTimeoutMs);
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    boolean hasKey() { return !apiKey.isEmpty(); }

    @Override
    public Response search(Map<String, String> params) throws TransportTimeoutException, TransportIoException {
        String query = params.entrySet().stream()
                .map(e -> enc(e.getKey()) + "=" + enc(e.getValue())).collect(Collectors.joining("&"))
                + "&apiKey=" + enc(apiKey);
        HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/v1/geocode/search?" + query))
                .timeout(readTimeout).header("Accept", "application/json").GET().build();
        try {
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Response(res.statusCode(), res.body());
        } catch (HttpTimeoutException e) {
            throw new TransportTimeoutException();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransportIoException();
        } catch (IOException e) {
            // Deliberately drop the original exception: its message may embed the request URL (and so the key).
            throw new TransportIoException();
        }
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    @Override public String toString() { return "JdkGeoapifyTransport[" + baseUrl + ", key=" + (hasKey() ? "set" : "missing") + "]"; }
}
