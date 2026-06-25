package br.uerj.multiagentes.contracts.message;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public record CodeAnalysisRequest(
        @SerializedName("run_id") String runId,
        @SerializedName("temporary_repositories") List<TemporaryRepository> temporaryRepositories,
        @SerializedName("selected_metrics") List<String> selectedMetrics) {
}
