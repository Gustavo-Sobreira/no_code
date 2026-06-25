package br.uerj.multiagentes.analysis;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class HttpSonarAnalysisClient implements SonarAnalysisClient {
    private static final Set<String> SUPPORTED_METRICS = Set.of(
            "bugs",
            "vulnerabilities",
            "security_hotspots",
            "code_smells",
            "complexity",
            "coverage");

    private final HttpClient httpClient;
    private final String workerUrl;
    private final String sonarUrl;
    private final String sonarToken;
    private final int metricAttempts;
    private final long retryDelayMillis;
    private final Duration workerTimeout;
    private final Gson gson = new Gson();

    public HttpSonarAnalysisClient(
            HttpClient httpClient,
            String workerUrl,
            String sonarUrl,
            String sonarToken,
            int metricAttempts,
            long retryDelayMillis,
            Duration workerTimeout) {
        this.httpClient = httpClient;
        this.workerUrl = workerUrl;
        this.sonarUrl = sonarUrl;
        this.sonarToken = sonarToken;
        this.metricAttempts = metricAttempts;
        this.retryDelayMillis = retryDelayMillis;
        this.workerTimeout = workerTimeout;
    }

    @Override
    public Map<String, Number> analyze(
            String runId,
            Path repository,
            String projectKey,
            String projectName,
            List<String> selectedMetrics) throws Exception {
        runScanner(runId, repository, projectKey, projectName);
        List<String> metrics = selectedMetrics.stream()
                .filter(SUPPORTED_METRICS::contains)
                .distinct()
                .toList();
        if (metrics.isEmpty()) {
            metrics = SUPPORTED_METRICS.stream().sorted().toList();
        }
        return fetchMetrics(projectKey, metrics);
    }

    private void runScanner(
            String runId,
            Path repository,
            String projectKey,
            String projectName) throws Exception {
        String requestBody = gson.toJson(Map.of(
                "run_id", runId,
                "repo_path", repository.toString(),
                "sonar_project_key", projectKey,
                "sonar_project_name", projectName));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(workerUrl))
                .timeout(workerTimeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();
        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        JsonObject payload = parseObject(response.body());
        boolean ok = payload.has("ok") && payload.get("ok").getAsBoolean();
        int exitCode = payload.has("exit_code") ? payload.get("exit_code").getAsInt() : -1;
        if (response.statusCode() < 200 || response.statusCode() >= 300 || !ok || exitCode != 0) {
            throw new IllegalStateException(
                    "Sonar worker failed with HTTP " + response.statusCode() + " and exit_code " + exitCode);
        }
    }

    private Map<String, Number> fetchMetrics(String projectKey, List<String> metrics) throws Exception {
        for (int attempt = 1; attempt <= metricAttempts; attempt++) {
            HttpRequest.Builder request = HttpRequest.newBuilder()
                    .uri(URI.create(sonarUrl + "/api/measures/component?component="
                            + encode(projectKey) + "&metricKeys=" + encode(String.join(",", metrics))))
                    .timeout(Duration.ofSeconds(60))
                    .GET();
            if (!sonarToken.isBlank()) {
                String credentials = Base64.getEncoder().encodeToString(
                        (sonarToken + ":").getBytes(StandardCharsets.UTF_8));
                request.header("Authorization", "Basic " + credentials);
            }
            HttpResponse<String> response =
                    httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException(
                        "Sonar measures API returned HTTP " + response.statusCode());
            }
            Map<String, Number> values = parseMeasures(response.body(), metrics);
            if (!values.isEmpty()) {
                return values;
            }
            if (attempt < metricAttempts) {
                Thread.sleep(retryDelayMillis);
            }
        }
        throw new IllegalStateException("SonarQube metrics were not available after analysis");
    }

    private Map<String, Number> parseMeasures(String body, List<String> requestedMetrics) {
        JsonObject root = parseObject(body);
        if (!root.has("component") || !root.get("component").isJsonObject()) {
            return Map.of();
        }
        JsonArray measures = root.getAsJsonObject("component").getAsJsonArray("measures");
        if (measures == null || measures.isEmpty()) {
            return Map.of();
        }
        Map<String, Number> values = new LinkedHashMap<>();
        requestedMetrics.forEach(metric -> values.put(metric, 0));
        for (JsonElement element : measures) {
            JsonObject measure = element.getAsJsonObject();
            String metric = measure.get("metric").getAsString();
            if (values.containsKey(metric) && measure.has("value")) {
                values.put(metric, parseNumber(measure.get("value").getAsString()));
            }
        }
        return values;
    }

    private Number parseNumber(String value) {
        double parsed = Double.parseDouble(value);
        if (parsed == Math.rint(parsed)) {
            return Long.valueOf((long) parsed);
        }
        return Double.valueOf(parsed);
    }

    private JsonObject parseObject(String body) {
        JsonElement parsed = JsonParser.parseString(body == null || body.isBlank() ? "{}" : body);
        return parsed.isJsonObject() ? parsed.getAsJsonObject() : new JsonObject();
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
