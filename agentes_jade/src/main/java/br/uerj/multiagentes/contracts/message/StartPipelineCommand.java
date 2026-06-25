package br.uerj.multiagentes.contracts.message;

import br.uerj.multiagentes.contracts.enums.AnalysisGranularity;
import br.uerj.multiagentes.contracts.enums.VersioningStrategy;
import com.google.gson.annotations.SerializedName;
import java.util.List;

public record StartPipelineCommand(
        @SerializedName("run_id") String runId,
        @SerializedName("repository_url") String repositoryUrl,
        @SerializedName("versioning_strategy") VersioningStrategy versioningStrategy,
        @SerializedName("version_count") int versionCount,
        AnalysisGranularity granularity,
        @SerializedName("selected_metrics") List<String> selectedMetrics,
        @SerializedName("created_at") String createdAt) {
}
