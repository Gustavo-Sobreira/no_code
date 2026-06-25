package br.uerj.multiagentes.coordinator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.uerj.multiagentes.contracts.enums.AnalysisGranularity;
import br.uerj.multiagentes.contracts.enums.VersioningStrategy;
import br.uerj.multiagentes.contracts.message.NormalizedPipelineCommand;
import java.util.List;
import org.junit.jupiter.api.Test;

class PipelineRequestNormalizerTest {
    private final PipelineRequestNormalizer normalizer = new PipelineRequestNormalizer();

    @Test
    void normalizesCurrentUiPayload() {
        NormalizedPipelineCommand command = normalizer.normalize("""
                {
                  "repository": "https://github.com/owner/project",
                  "analysis_window": {
                    "type": "versions",
                    "value": 5,
                    "version_preference": "minor"
                  },
                  "metrics": ["bugs", "coverage"]
                }
                """);

        assertEquals("https://github.com/owner/project.git", command.repositoryUrl());
        assertEquals(5, command.analysisWindow().value());
        assertEquals(VersioningStrategy.MINOR, command.analysisWindow().versionPreference());
        assertEquals(AnalysisGranularity.VERSION, command.granularity());
        assertEquals(List.of("bugs", "coverage"), command.selectedMetrics());
    }

    @Test
    void preservesNormalizedPayload() {
        NormalizedPipelineCommand command = normalizer.normalize("""
                {
                  "run_id": "run-123",
                  "repository_url": "https://example.com/project.git",
                  "versioning_strategy": "major",
                  "version_count": 3,
                  "granularity": "commit",
                  "selected_metrics": ["vulnerabilities"]
                }
                """);

        assertEquals("run-123", command.runId());
        assertEquals(VersioningStrategy.MAJOR, command.analysisWindow().versionPreference());
        assertEquals(AnalysisGranularity.COMMIT, command.granularity());
    }

    @Test
    void rejectsMissingRepository() {
        assertThrows(
                IllegalArgumentException.class,
                () -> normalizer.normalize("{\"version_count\": 3}"));
    }
}
