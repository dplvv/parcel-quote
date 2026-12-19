package io.github.dplvv.parcelquote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

// Use a real loopback socket and let the OS allocate the port.
class QuoteServerTest {
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .proxy(HttpClient.Builder.NO_PROXY)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private static QuoteServer server;

    @BeforeAll
    static void startServer() throws IOException {
        server = new QuoteServer(new InetSocketAddress("127.0.0.1", 0));
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.close();
        }
    }

    private HttpResponse<String> send(String method, String path, int status)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                .timeout(Duration.ofSeconds(5))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode());
        assertEquals("application/json; charset=utf-8", response.headers().firstValue("Content-Type").orElseThrow());
        if (status >= 400 && !"HEAD".equals(method)) {
            assertTrue(response.body().matches("\\{\"error\":\"[^\"\\\\]+\"\\}"), response::body);
        }
        return response;
    }

    @Test
    void healthChecksServerWithoutRequestingAQuote() throws Exception {
        assertEquals("{\"status\":\"ok\"}", send("GET", "/health", 200).body());
    }

    @Test
    void calculatesRegionalQuote() throws Exception {
        assertEquals("{\"zone\":\"regional\",\"grams\":1250,\"rubles\":390}",
                send("GET", "/quote?zone=regional&grams=1250", 200).body());
    }

    @Test
    void decodesParametersInEitherOrderAndPrintsCanonicalNumbers() throws Exception {
        assertEquals("{\"zone\":\"local\",\"grams\":501,\"rubles\":220}",
                send("GET", "/quote?grams=0050%31&zone=loc%61l", 200).body());
    }

    @Test
    void acceptsBothEndsOfTheWeightRange() throws Exception {
        assertEquals("{\"zone\":\"local\",\"grams\":1,\"rubles\":180}",
                send("GET", "/quote?zone=local&grams=1", 200).body());
        assertEquals("{\"zone\":\"regional\",\"grams\":30000,\"rubles\":4095}",
                send("GET", "/quote?zone=regional&grams=30000", 200).body());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/health?zone=regional", "/quote", "/quote?", "/quote?zone=local", "/quote?grams=501",
        "/quote?zone=local&grams", "/quote?zone=&grams=501", "/quote?zone=local&grams=",
        "/quote?zone=remote&grams=501", "/quote?zone=local&grams=0", "/quote?zone=local&grams=30001",
        "/quote?zone=local&grams=99999999999", "/quote?zone=local&grams=1.5", "/quote?zone=local&grams=+1",
        "/quote?zone=local&grams=%EF%BC%91", "/quote?zone=local&grams=1&foo=2",
        "/quote?zone=local&grams=1&grams=2", "/quote?zone=local&grams=1&%7Aone=local",
        "/quote?zone=local%26grams%3D501", "/quote?zone=local&grams=1&"
    })
    void rejectsMalformedOrAmbiguousRequests(String path) throws Exception {
        send("GET", path, 400);
    }

    @Test
    void rejectsOversizeQueryEvenIfTheWeightWouldBeValid() throws Exception {
        send("GET", "/quote?zone=local&grams=" + "0".repeat(512) + "1", 400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/", "/healthcheck", "/quote/", "/Quote", "/%71uote?zone=local&grams=1"})
    void onlyExactRoutesAreAccepted(String path) throws Exception {
        send("GET", path, 404);
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE", "HEAD"})
    void advertisesGetForUnsupportedMethods(String method) throws Exception {
        HttpResponse<String> response = send(method, "/quote?zone=local&grams=1", 405);
        assertEquals("GET", response.headers().firstValue("Allow").orElseThrow());
        if ("HEAD".equals(method)) {
            assertEquals("", response.body());
        }
    }
}
