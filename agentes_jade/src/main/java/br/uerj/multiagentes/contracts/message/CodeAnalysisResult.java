package br.uerj.multiagentes.contracts.message;

import com.google.gson.annotations.SerializedName;

public record CodeAnalysisResult(
        @SerializedName("run_id") String runId,
        @SerializedName("analyzed_repositories") int analyzedRepositories,
        @SerializedName("failed_repositories") int failedRepositories,
        @SerializedName("result_collection") String resultCollection) {
}
