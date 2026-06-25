package br.uerj.multiagentes.contracts.message;

import com.google.gson.annotations.SerializedName;

public record LlmSynthesisResult(
        @SerializedName("run_id") String runId,
        @SerializedName("result_collection") String resultCollection,
        boolean finalized) {
}
