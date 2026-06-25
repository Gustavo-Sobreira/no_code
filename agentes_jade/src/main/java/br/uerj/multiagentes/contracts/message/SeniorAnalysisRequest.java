package br.uerj.multiagentes.contracts.message;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public record SeniorAnalysisRequest(
        @SerializedName("run_id") String runId,
        @SerializedName("input_collections") List<String> inputCollections) {
}
