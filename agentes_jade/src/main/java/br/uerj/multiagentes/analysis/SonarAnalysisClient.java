package br.uerj.multiagentes.analysis;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public interface SonarAnalysisClient {
    Map<String, Number> analyze(
            String runId,
            Path repository,
            String projectKey,
            String projectName,
            List<String> selectedMetrics) throws Exception;
}
