package io.github.dplvv.parcelquote;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class QuoteServer implements AutoCloseable {
    private static final Set<String> FIELDS = Set.of("zone", "grams");
    private static final String INVALID_QUOTE = "{\"error\":\"Expected a local or regional zone"
            + " and whole grams from 1 to " + Tariff.MAX_GRAMS + ".\"}";

    private final HttpServer server;
    private final ThreadPoolExecutor workers = new ThreadPoolExecutor(
            4, 4, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64),
            new ThreadPoolExecutor.CallerRunsPolicy());

    QuoteServer(InetSocketAddress address) throws IOException {
        server = HttpServer.create(address, 0);
        server.createContext("/", QuoteServer::handle);
        server.setExecutor(workers);
        server.start();
    }

    int port() {
        return server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(1);
        workers.shutdownNow();
    }

    private static void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            URI request = exchange.getRequestURI();
            String path = request.getRawPath();
            if (!"/health".equals(path) && !"/quote".equals(path)) {
                respond(exchange, 404, "{\"error\":\"Unknown endpoint.\"}");
            } else if (!"GET".equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", "GET");
                respond(exchange, 405, "{\"error\":\"Use GET.\"}");
            } else if ("/health".equals(path)) {
                if (request.getRawQuery() == null) {
                    respond(exchange, 200, "{\"status\":\"ok\"}");
                } else {
                    respond(exchange, 400, "{\"error\":\"Health takes no parameters.\"}");
                }
            } else {
                String json;
                try {
                    json = quote(request.getRawQuery());
                } catch (IllegalArgumentException invalid) {
                    respond(exchange, 400, INVALID_QUOTE);
                    return;
                }
                respond(exchange, 200, json);
            }
        }
    }

    private static String quote(String query) {
        if (query == null || query.length() > 512) {
            throw new IllegalArgumentException("Invalid query length");
        }
        // Split before decoding so encoded '&' and '=' cannot introduce new fields.
        Map<String, String> fields = new HashMap<>();
        for (String part : query.split("&", -1)) {
            int equals = part.indexOf('=');
            if (equals < 1) {
                throw new IllegalArgumentException("Expected name=value");
            }
            String key = URLDecoder.decode(part.substring(0, equals), UTF_8);
            String value = URLDecoder.decode(part.substring(equals + 1), UTF_8);
            if (!FIELDS.contains(key) || fields.putIfAbsent(key, value) != null) {
                throw new IllegalArgumentException("Unexpected or duplicate field");
            }
        }
        if (!fields.keySet().equals(FIELDS)) {
            throw new IllegalArgumentException("Missing field");
        }
        return ParcelQuote.quoteJson(fields.get("zone"), fields.get("grams"));
    }

    private static void respond(HttpExchange exchange, int status, String json) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        if ("HEAD".equals(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(status, -1);
            return;
        }
        byte[] body = json.getBytes(UTF_8);
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
