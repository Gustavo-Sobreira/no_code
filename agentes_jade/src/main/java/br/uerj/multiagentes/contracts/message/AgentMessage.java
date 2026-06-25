package br.uerj.multiagentes.contracts.message;

import br.uerj.multiagentes.contracts.enums.MessageOntology;
import com.google.gson.annotations.SerializedName;

public record AgentMessage<T>(
        @SerializedName("run_id") String runId,
        @SerializedName("source_agent") String sourceAgent,
        @SerializedName("target_agent") String targetAgent,
        MessageOntology ontology,
        @SerializedName("created_at") String createdAt,
        T payload) {
}
