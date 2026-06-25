package br.uerj.multiagentes.contracts.message;

import com.google.gson.annotations.SerializedName;

public record SeniorAnalysisResult(
        @SerializedName("run_id") String runId,
        @SerializedName("assessment_type") String assessmentType,
        @SerializedName("result_collection") String resultCollection) {
}
