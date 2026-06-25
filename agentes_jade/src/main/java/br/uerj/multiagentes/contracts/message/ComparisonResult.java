package br.uerj.multiagentes.contracts.message;

import com.google.gson.annotations.SerializedName;

public record ComparisonResult(
        @SerializedName("run_id") String runId,
        @SerializedName("comparison_count") int comparisonCount,
        @SerializedName("result_collection") String resultCollection) {
}
