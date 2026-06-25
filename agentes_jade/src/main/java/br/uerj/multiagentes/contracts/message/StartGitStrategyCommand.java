package br.uerj.multiagentes.contracts.message;

import br.uerj.multiagentes.contracts.enums.AnalysisGranularity;
import br.uerj.multiagentes.contracts.enums.VersioningStrategy;
import com.google.gson.annotations.SerializedName;

public record StartGitStrategyCommand(
        @SerializedName("run_id") String runId,
        @SerializedName("repository_url") String repositoryUrl,
        @SerializedName("repository_path") String repositoryPath,
        @SerializedName("versioning_strategy") VersioningStrategy versioningStrategy,
        @SerializedName("version_count") int versionCount,
        AnalysisGranularity granularity,
        @SerializedName("max_commits_per_minor") int maxCommitsPerMinor) {
}
