package br.uerj.multiagentes.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.junit.jupiter.api.Test;

class PipelineCollectionsTest {
    @Test
    void exposesExactlyTheRequiredCollections() {
        Set<String> collections = Set.of(
                PipelineCollections.PIPELINE_RUNS,
                PipelineCollections.GIT_REPOSITORIES,
                PipelineCollections.VERSION_SELECTIONS,
                PipelineCollections.TEMPORARY_REPOSITORIES,
                PipelineCollections.CODE_ANALYSIS_RESULTS,
                PipelineCollections.COMPARISON_RESULTS,
                PipelineCollections.SENIOR_ASSESSMENTS,
                PipelineCollections.LLM_REPORTS,
                PipelineCollections.AGENT_LOGS);

        assertEquals(9, collections.size());
        assertEquals(
                Set.of(
                        "pipeline_runs",
                        "git_repositories",
                        "version_selections",
                        "temporary_repositories",
                        "code_analysis_results",
                        "comparison_results",
                        "senior_assessments",
                        "llm_reports",
                        "agent_logs"),
                collections);
    }
}
