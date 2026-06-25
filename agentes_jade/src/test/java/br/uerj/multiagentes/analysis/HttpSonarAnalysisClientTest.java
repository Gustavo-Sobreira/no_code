package br.uerj.multiagentes.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HttpSonarAnalysisClientTest {
    @Test
    void scansAndNormalizesRequestedMetrics() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/scan", exchange -> respond(exchange, """
                {"ok":true,"exit_code":0}
                """));
        server.createContext("/api/measures/component", exchange -> respond(exchange, """
                {"component":{"measures":[
                  {"metric":"bugs","value":"2"},
                  {"metric":"coverage","value":"75.5"}
                ]}}
                """));
        server.start();
        try {
            String baseUrl = "http://localhost:" + server.getAddress().getPort();
            HttpSonarAnalysisClient client = new HttpSonarAnalysisClient(
                    HttpClient.newHttpClient(),
                    baseUrl + "/scan",
                    baseUrl,
                    "",
                    1,
                    0,
                    Duration.ofSeconds(5));

            Map<String, Number> metrics = client.analyze(
                    "run-1",
                    Path.of("/data/repos_temp/repository"),
                    "sma:run-1:abc123",
                    "repository",
                    List.of("bugs", "vulnerabilities", "coverage"));

            assertEquals(2L, metrics.get("bugs"));
            assertEquals(0, metrics.get("vulnerabilities"));
            assertEquals(75.5, metrics.get("coverage"));
        } finally {
            server.stop(0);
        }
    }

    private void respond(com.sun.net.httpserver.HttpExchange exchange, String body)
            throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
