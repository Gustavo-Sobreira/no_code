package br.uerj.multiagentes.coordinator;

import br.uerj.multiagentes.contracts.enums.AnalysisGranularity;
import br.uerj.multiagentes.contracts.enums.VersioningStrategy;
import br.uerj.multiagentes.contracts.message.AnalysisWindow;
import br.uerj.multiagentes.contracts.message.NormalizedPipelineCommand;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class PipelineRequestNormalizer {
    private static final List<String> DEFAULT_METRICS = List.of(
            "bugs", "vulnerabilities", "security_hotspots");

    public NormalizedPipelineCommand normalize(String json) {
        JsonObject payload = JsonParser.parseString(json).getAsJsonObject();
        JsonObject window = object(payload, "analysis_window");

        String runId = firstText(payload, "run_id");
        if (runId.isBlank()) {
            runId = UUID.randomUUID().toString();
        }

        String repositoryUrl = normalizeRepositoryUrl(firstText(
                payload, "repository_url", "repository", "repo_url"));
        if (repositoryUrl.isBlank()) {
            throw new IllegalArgumentException("repository_url is required");
        }

        VersioningStrategy strategy = parseStrategy(firstNonBlank(
                firstText(payload, "versioning_strategy", "version_preference"),
                firstText(window, "version_preference")));
        int versionCount = firstPositiveInt(
                integer(payload, "version_count"),
                integer(window, "value"),
                3);
        AnalysisGranularity granularity = parseGranularity(firstText(payload, "granularity"));
        String windowType = firstNonBlank(firstText(window, "type"), "versions");
        List<String> selectedMetrics = stringList(payload, "selected_metrics", "metrics");
        if (selectedMetrics.isEmpty()) {
            selectedMetrics = DEFAULT_METRICS;
        }

        return new NormalizedPipelineCommand(
                runId,
                repositoryUrl,
                new AnalysisWindow(windowType, versionCount, strategy),
                granularity,
                List.copyOf(selectedMetrics));
    }

    private String normalizeRepositoryUrl(String value) {
        String normalized = value == null ? "" : value.trim();
        int treeIndex = normalized.indexOf("/tree/");
        if (treeIndex >= 0) {
            normalized = normalized.substring(0, treeIndex);
        }
        if (normalized.startsWith("https://github.com/") && !normalized.endsWith(".git")) {
            normalized += ".git";
        }
        return normalized;
    }

    private VersioningStrategy parseStrategy(String value) {
        String normalized = firstNonBlank(value, "major").toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "major" -> VersioningStrategy.MAJOR;
            case "minor" -> VersioningStrategy.MINOR;
            default -> throw new IllegalArgumentException("versioning_strategy must be major or minor");
        };
    }

    private AnalysisGranularity parseGranularity(String value) {
        String normalized = firstNonBlank(value, "version").toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "version" -> AnalysisGranularity.VERSION;
            case "commit" -> AnalysisGranularity.COMMIT;
            default -> throw new IllegalArgumentException("granularity must be version or commit");
        };
    }

    private List<String> stringList(JsonObject payload, String... names) {
        for (String name : names) {
            JsonElement element = payload.get(name);
            if (element == null || !element.isJsonArray()) {
                continue;
            }
            JsonArray array = element.getAsJsonArray();
            List<String> values = new ArrayList<>();
            array.forEach(item -> {
                if (item.isJsonPrimitive() && !item.getAsString().isBlank()) {
                    values.add(item.getAsString());
                }
            });
            return values;
        }
        return List.of();
    }

    private JsonObject object(JsonObject payload, String name) {
        JsonElement element = payload.get(name);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
    }

    private int integer(JsonObject payload, String name) {
        JsonElement element = payload.get(name);
        if (element == null || !element.isJsonPrimitive()) {
            return 0;
        }
        try {
            return element.getAsInt();
        } catch (RuntimeException ignored) {
            return 0;
        }
    }

    private int firstPositiveInt(int... values) {
        for (int value : values) {
            if (value > 0) {
                return value;
            }
        }
        throw new IllegalArgumentException("version_count must be greater than zero");
    }

    private String firstText(JsonObject payload, String... names) {
        for (String name : names) {
            JsonElement element = payload.get(name);
            if (element != null && element.isJsonPrimitive()) {
                String value = element.getAsString().trim();
                if (!value.isBlank()) {
                    return value;
                }
            }
        }
        return "";
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }
}
