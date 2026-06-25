package br.uerj.multiagentes.contracts.message;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public record LlmSynthesisRequest(
        @SerializedName("run_id") String runId,
        @SerializedName("required_inputs") List<String> requiredInputs) {
}
