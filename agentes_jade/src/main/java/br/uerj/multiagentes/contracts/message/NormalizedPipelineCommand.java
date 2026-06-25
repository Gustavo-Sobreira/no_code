package br.uerj.multiagentes.contracts.message;

import br.uerj.multiagentes.contracts.enums.AnalysisGranularity;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public record NormalizedPipelineCommand(
        @SerializedName("run_id") String runId,
        @SerializedName("repository_url") String repositoryUrl,
        @SerializedName("analysis_window") AnalysisWindow analysisWindow,
        AnalysisGranularity granularity,
        @SerializedName("selected_metrics") List<String> selectedMetrics) {
}
